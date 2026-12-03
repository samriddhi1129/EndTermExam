package com.overlayguard.backend.service;

import com.overlayguard.backend.config.ScoringProperties;
import com.overlayguard.backend.dto.flag.FlagBroadcastEvent;
import com.overlayguard.backend.dto.session.SignalBatchRequest;
import com.overlayguard.backend.dto.session.SignalBatchResponse;
import com.overlayguard.backend.dto.session.SignalEventRequest;
import com.overlayguard.backend.dto.session.SignalResponse;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Session;
import com.overlayguard.backend.entity.Signal;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.SessionStatus;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import com.overlayguard.backend.exception.BadRequestException;
import com.overlayguard.backend.exception.ForbiddenOperationException;
import com.overlayguard.backend.exception.ResourceNotFoundException;
import com.overlayguard.backend.mapper.EntityMapper;
import com.overlayguard.backend.repository.FlagRepository;
import com.overlayguard.backend.repository.SessionRepository;
import com.overlayguard.backend.repository.SignalRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates, deduplicates, scores, and persists batched first-party page-integrity signals.
 */
@Service
public class SignalIngestionService {

    private static final Logger log = LoggerFactory.getLogger(SignalIngestionService.class);
    private static final int MAX_METADATA_KEYS = 20;
    private static final int MAX_METADATA_STRING_LENGTH = 500;
    private static final Set<String> PROHIBITED_METADATA_KEYS = Set.of(
        "screenshot", "screenshots", "keystroke", "keystrokes", "clipboard", "clipboarddata",
        "browsinghistory", "history", "os", "operatingsystem", "platform", "extensions",
        "browserextensions", "innerhtml", "outerhtml", "textcontent", "inputvalue", "cookie", "cookies"
    );

    private final SessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final FlagRepository flagRepository;
    private final SignalScoringService scoringService;
    private final ScoringProperties scoringProperties;
    private final FlagEventPublisher flagEventPublisher;
    private final EntityMapper mapper;

    public SignalIngestionService(
        SessionRepository sessionRepository,
        SignalRepository signalRepository,
        FlagRepository flagRepository,
        SignalScoringService scoringService,
        ScoringProperties scoringProperties,
        FlagEventPublisher flagEventPublisher,
        EntityMapper mapper
    ) {
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.flagRepository = flagRepository;
        this.scoringService = scoringService;
        this.scoringProperties = scoringProperties;
        this.flagEventPublisher = flagEventPublisher;
        this.mapper = mapper;
    }

    @Transactional
    public SignalBatchResponse ingestBatch(
        UUID sessionId,
        SignalBatchRequest request,
        CustomUserDetails actor
    ) {
        Session session = sessionRepository.findWithDetailsById(sessionId)
            .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionId));

        if (!session.getCandidate().getId().equals(actor.getId())) {
            throw new ForbiddenOperationException("Candidates may only submit signals for their own session");
        }

        if (session.getStatus() != SessionStatus.ACTIVE) {
            throw new BadRequestException("Signals can only be submitted to an ACTIVE examination session");
        }

        if (request.signals().size() > scoringProperties.getMaxBatchSize()) {
            throw new BadRequestException(
                "Signal batch size " + request.signals().size()
                    + " exceeds maximum allowed size of " + scoringProperties.getMaxBatchSize()
            );
        }

        // Validate privacy and structural bounds on all signals before persisting
        for (SignalEventRequest event : request.signals()) {
            validateAndSanitizeMetadata(event.metadata());
        }

        String batchId = (request.batchId() != null && !request.batchId().isBlank())
            ? request.batchId().trim()
            : UUID.randomUUID().toString();

        // Batch-level idempotency check
        if (request.batchId() != null && !request.batchId().isBlank()
            && signalRepository.existsBySessionIdAndBatchId(sessionId, batchId)) {
            log.info("Ignoring duplicate signal batchId={} for sessionId={}", batchId, sessionId);
            Optional<Flag> latestFlag = flagRepository.findTopBySessionIdOrderByCreatedAtDesc(sessionId);
            double currentScore = session.getCumulativeScore();
            return new SignalBatchResponse(
                batchId,
                sessionId,
                0,
                request.signals().size(),
                currentScore,
                scoringService.classifySeverity(currentScore),
                false,
                latestFlag.map(Flag::getId).orElse(null),
                latestFlag.map(Flag::getStatus).orElse(null),
                List.of()
            );
        }

        Set<String> requestedClientEventIds = request.signals().stream()
            .map(SignalEventRequest::clientEventId)
            .filter(id -> id != null && !id.isBlank())
            .map(String::trim)
            .collect(Collectors.toSet());

        Set<String> existingClientEventIds = requestedClientEventIds.isEmpty()
            ? Set.of()
            : signalRepository.findExistingClientEventIds(sessionId, requestedClientEventIds);

        Set<String> seenClientEventIdsInBatch = new HashSet<>();
        Set<String> seenTypeTimestampInBatch = new HashSet<>();
        List<Signal> acceptedSignals = new ArrayList<>();
        int duplicateCount = 0;
        double addedScore = 0.0;

        for (SignalEventRequest event : request.signals()) {
            String normalizedClientEventId = (event.clientEventId() != null && !event.clientEventId().isBlank())
                ? event.clientEventId().trim()
                : null;
            String typeTimestampKey = event.signalType().name() + "|" + event.timestamp().toString();

            boolean isDuplicate = false;
            if (normalizedClientEventId != null) {
                if (existingClientEventIds.contains(normalizedClientEventId)
                    || !seenClientEventIdsInBatch.add(normalizedClientEventId)) {
                    isDuplicate = true;
                }
            } else {
                if (!seenTypeTimestampInBatch.add(typeTimestampKey)
                    || signalRepository.existsBySessionIdAndSignalTypeAndTimestamp(
                        sessionId, event.signalType(), event.timestamp())) {
                    isDuplicate = true;
                }
            }

            if (isDuplicate) {
                duplicateCount++;
                continue;
            }

            double signalScore = scoringService.scoreFor(event.signalType());
            Severity signalSeverity = scoringService.classifySeverity(signalScore);

            Signal signal = new Signal();
            signal.setSession(session);
            signal.setSignalType(event.signalType());
            signal.setSeverity(signalSeverity);
            signal.setMetadata(validateAndSanitizeMetadata(event.metadata()));
            signal.setTimestamp(event.timestamp());
            signal.setBatchId(batchId);
            signal.setClientEventId(normalizedClientEventId);

            acceptedSignals.add(signal);
            addedScore += signalScore;
        }

        List<Signal> savedSignals = acceptedSignals.isEmpty()
            ? List.of()
            : signalRepository.saveAll(acceptedSignals);

        double updatedScore = session.getCumulativeScore() + addedScore;
        session.setCumulativeScore(updatedScore);
        sessionRepository.save(session);

        Severity sessionSeverity = scoringService.classifySeverity(updatedScore);
        boolean flagTriggered = false;
        Flag activeFlag = null;

        if (addedScore > 0.0 && scoringService.crossesFlagThreshold(updatedScore)) {
            activeFlag = upsertFlag(session, updatedScore, sessionSeverity);
            flagTriggered = true;

            List<SignalType> distinctTypes = savedSignals.stream()
                .map(Signal::getSignalType)
                .distinct()
                .toList();
            flagEventPublisher.publishFlagEvent(new FlagBroadcastEvent(
                session.getExam().getId(),
                session.getId(),
                activeFlag.getId(),
                distinctTypes,
                updatedScore,
                activeFlag.getSeverity(),
                activeFlag.getStatus(),
                Instant.now(),
                true
            ));
        } else {
            activeFlag = flagRepository.findTopBySessionIdOrderByCreatedAtDesc(sessionId).orElse(null);
        }

        List<SignalResponse> signalResponses = savedSignals.stream()
            .map(mapper::toSignalResponse)
            .toList();

        return new SignalBatchResponse(
            batchId,
            sessionId,
            savedSignals.size(),
            duplicateCount,
            updatedScore,
            sessionSeverity,
            flagTriggered,
            activeFlag != null ? activeFlag.getId() : null,
            activeFlag != null ? activeFlag.getStatus() : null,
            signalResponses
        );
    }

    private Flag upsertFlag(Session session, double score, Severity severity) {
        Optional<Flag> existingOpt = flagRepository.findTopBySessionIdOrderByCreatedAtDesc(session.getId());
        if (existingOpt.isPresent()) {
            Flag existing = existingOpt.get();
            if (existing.getStatus() != FlagStatus.DISMISSED && existing.getStatus() != FlagStatus.CONFIRMED_CUE) {
                existing.setScore(score);
                existing.setSeverity(severity);
                return flagRepository.save(existing);
            }
        }

        Flag newFlag = new Flag();
        newFlag.setSession(session);
        newFlag.setExam(session.getExam());
        newFlag.setScore(score);
        newFlag.setSeverity(severity);
        newFlag.setStatus(FlagStatus.OPEN);
        return flagRepository.save(newFlag);
    }

    private Map<String, Object> validateAndSanitizeMetadata(Map<String, Object> rawMetadata) {
        if (rawMetadata == null || rawMetadata.isEmpty()) {
            return new HashMap<>();
        }
        if (rawMetadata.size() > MAX_METADATA_KEYS) {
            throw new BadRequestException("Signal metadata cannot exceed " + MAX_METADATA_KEYS + " entries");
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rawMetadata.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank()) {
                continue;
            }
            String normalizedKey = key.replaceAll("[_\\-\\s]", "").toLowerCase(Locale.ROOT);
            if (PROHIBITED_METADATA_KEYS.contains(normalizedKey)) {
                throw new BadRequestException("Signal metadata contains prohibited privacy field: " + key);
            }
            Object value = entry.getValue();
            if (value instanceof String strVal && strVal.length() > MAX_METADATA_STRING_LENGTH) {
                sanitized.put(key, strVal.substring(0, MAX_METADATA_STRING_LENGTH));
            } else {
                sanitized.put(key, value);
            }
        }
        return sanitized;
    }
}
