package com.overlayguard.backend.service;

import com.overlayguard.backend.dto.flag.FlagResponse;
import com.overlayguard.backend.dto.session.CreateSessionRequest;
import com.overlayguard.backend.dto.session.SessionResponse;
import com.overlayguard.backend.dto.session.SessionTimelineResponse;
import com.overlayguard.backend.dto.session.SignalResponse;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.ExamAssignment;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Review;
import com.overlayguard.backend.entity.Session;
import com.overlayguard.backend.entity.enums.AssignmentStatus;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.entity.enums.SessionStatus;
import com.overlayguard.backend.exception.BadRequestException;
import com.overlayguard.backend.exception.ConflictException;
import com.overlayguard.backend.exception.ForbiddenOperationException;
import com.overlayguard.backend.exception.ResourceNotFoundException;
import com.overlayguard.backend.mapper.EntityMapper;
import com.overlayguard.backend.repository.ExamAssignmentRepository;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.FlagRepository;
import com.overlayguard.backend.repository.ReviewRepository;
import com.overlayguard.backend.repository.SessionRepository;
import com.overlayguard.backend.repository.SignalRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {

    private final SessionRepository sessionRepository;
    private final ExamRepository examRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final UserRepository userRepository;
    private final SignalRepository signalRepository;
    private final FlagRepository flagRepository;
    private final ReviewRepository reviewRepository;
    private final ExamAuthorizationService authorizationService;
    private final EntityMapper mapper;

    public SessionService(
        SessionRepository sessionRepository,
        ExamRepository examRepository,
        ExamAssignmentRepository assignmentRepository,
        UserRepository userRepository,
        SignalRepository signalRepository,
        FlagRepository flagRepository,
        ReviewRepository reviewRepository,
        ExamAuthorizationService authorizationService,
        EntityMapper mapper
    ) {
        this.sessionRepository = sessionRepository;
        this.examRepository = examRepository;
        this.assignmentRepository = assignmentRepository;
        this.userRepository = userRepository;
        this.signalRepository = signalRepository;
        this.flagRepository = flagRepository;
        this.reviewRepository = reviewRepository;
        this.authorizationService = authorizationService;
        this.mapper = mapper;
    }

    @Transactional
    public SessionResponse startSession(CreateSessionRequest request, CustomUserDetails actor) {
        Exam exam = examRepository.findById(request.examId())
            .orElseThrow(() -> new ResourceNotFoundException("Examination not found: " + request.examId()));

        if (exam.getStatus() != ExamStatus.ACTIVE) {
            throw new BadRequestException("Examination is not currently active");
        }

        Instant now = Instant.now();
        if (now.isBefore(exam.getStartTime()) || now.isAfter(exam.getEndTime())) {
            throw new BadRequestException("Examination is outside its scheduled time window");
        }

        ExamAssignment assignment = assignmentRepository.findByExamIdAndCandidateId(exam.getId(), actor.getId())
            .orElseThrow(() -> new ForbiddenOperationException("Candidate is not assigned to this examination"));

        if (assignment.getStatus() == AssignmentStatus.REVOKED) {
            throw new ForbiddenOperationException("Candidate assignment has been revoked");
        }

        if (sessionRepository.existsByExamIdAndCandidateIdAndStatus(exam.getId(), actor.getId(), SessionStatus.ACTIVE)) {
            throw new ConflictException("An active session already exists for this candidate and examination");
        }

        Session session = new Session();
        session.setExam(exam);
        session.setCandidate(userRepository.getReferenceById(actor.getId()));
        session.setStartedAt(now);
        session.setStatus(SessionStatus.ACTIVE);
        session.setCumulativeScore(0.0);

        assignment.setStatus(AssignmentStatus.IN_PROGRESS);
        assignmentRepository.save(assignment);

        Session saved = sessionRepository.save(session);
        Session reloaded = sessionRepository.findWithDetailsById(saved.getId()).orElse(saved);
        return mapper.toSessionResponse(reloaded);
    }

    @Transactional(readOnly = true)
    public SessionResponse getSession(UUID sessionId, CustomUserDetails actor) {
        Session session = sessionRepository.findWithDetailsById(sessionId)
            .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionId));

        if (actor.getRole() == Role.CANDIDATE) {
            if (!session.getCandidate().getId().equals(actor.getId())) {
                throw new ForbiddenOperationException("Candidates may only access their own examination sessions");
            }
        } else {
            authorizationService.verifyExamMonitoringAccess(session.getExam().getId(), actor);
        }

        return mapper.toSessionResponse(session);
    }

    @Transactional(readOnly = true)
    public SessionTimelineResponse getSessionTimeline(UUID sessionId, CustomUserDetails actor) {
        Session session = sessionRepository.findWithDetailsById(sessionId)
            .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionId));

        authorizationService.verifyExamMonitoringAccess(session.getExam().getId(), actor);

        List<SignalResponse> signals = signalRepository.findBySessionIdOrderByTimestampAsc(sessionId).stream()
            .map(mapper::toSignalResponse)
            .toList();

        List<Flag> flags = flagRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
        Map<UUID, List<Review>> reviewsByFlagId = loadReviewsGrouped(flags);

        List<FlagResponse> flagResponses = flags.stream()
            .map(flag -> mapper.toFlagResponse(flag, reviewsByFlagId.getOrDefault(flag.getId(), List.of())))
            .toList();

        return new SessionTimelineResponse(
            session.getId(),
            session.getExam().getId(),
            session.getExam().getTitle(),
            session.getCandidate().getId(),
            session.getCandidate().getUsername(),
            session.getStatus(),
            session.getCumulativeScore(),
            session.getStartedAt(),
            session.getEndedAt(),
            signals,
            flagResponses
        );
    }

    private Map<UUID, List<Review>> loadReviewsGrouped(List<Flag> flags) {
        if (flags.isEmpty()) {
            return Map.of();
        }
        List<UUID> flagIds = flags.stream().map(Flag::getId).toList();
        return reviewRepository.findByFlagIdInOrderByReviewedAtDesc(flagIds).stream()
            .collect(Collectors.groupingBy(r -> r.getFlag().getId()));
    }
}
