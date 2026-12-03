package com.overlayguard.backend.service;

import com.overlayguard.backend.dto.common.PagedResponse;
import com.overlayguard.backend.dto.flag.FlagResponse;
import com.overlayguard.backend.dto.flag.ReviewFlagRequest;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Review;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.exception.ResourceNotFoundException;
import com.overlayguard.backend.mapper.EntityMapper;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.FlagRepository;
import com.overlayguard.backend.repository.ReviewRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlagService {

    private final FlagRepository flagRepository;
    private final ReviewRepository reviewRepository;
    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final ExamAuthorizationService authorizationService;
    private final EntityMapper mapper;

    public FlagService(
        FlagRepository flagRepository,
        ReviewRepository reviewRepository,
        ExamRepository examRepository,
        UserRepository userRepository,
        ExamAuthorizationService authorizationService,
        EntityMapper mapper
    ) {
        this.flagRepository = flagRepository;
        this.reviewRepository = reviewRepository;
        this.examRepository = examRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PagedResponse<FlagResponse> getExamFlags(
        UUID examId,
        FlagStatus status,
        Severity severity,
        Pageable pageable,
        CustomUserDetails actor
    ) {
        if (!examRepository.existsById(examId)) {
            throw new ResourceNotFoundException("Examination not found: " + examId);
        }
        authorizationService.verifyExamMonitoringAccess(examId, actor);

        Page<Flag> flagPage = fetchFilteredFlags(examId, status, severity, pageable);
        List<UUID> flagIds = flagPage.getContent().stream().map(Flag::getId).toList();
        Map<UUID, List<Review>> reviewsByFlagId = flagIds.isEmpty()
            ? Map.of()
            : reviewRepository.findByFlagIdInOrderByReviewedAtDesc(flagIds).stream()
                .collect(Collectors.groupingBy(r -> r.getFlag().getId()));

        return PagedResponse.from(
            flagPage.map(flag -> mapper.toFlagResponse(flag, reviewsByFlagId.getOrDefault(flag.getId(), List.of())))
        );
    }

    @Transactional
    public FlagResponse reviewFlag(UUID flagId, ReviewFlagRequest request, CustomUserDetails actor) {
        Flag flag = flagRepository.findWithDetailsById(flagId)
            .orElseThrow(() -> new ResourceNotFoundException("Flag not found: " + flagId));

        authorizationService.verifyExamMonitoringAccess(flag.getExam().getId(), actor);

        flag.setStatus(request.status());
        flagRepository.save(flag);

        Review review = new Review();
        review.setFlag(flag);
        review.setReviewer(userRepository.getReferenceById(actor.getId()));
        review.setReviewNotes(request.reviewNotes().trim());
        review.setReviewOutcome(request.reviewOutcome());
        review.setReviewedAt(Instant.now());
        reviewRepository.save(review);

        List<Review> reviews = reviewRepository.findByFlagIdOrderByReviewedAtDesc(flagId);
        return mapper.toFlagResponse(flag, reviews);
    }

    private Page<Flag> fetchFilteredFlags(
        UUID examId,
        FlagStatus status,
        Severity severity,
        Pageable pageable
    ) {
        if (status != null && severity != null) {
            return flagRepository.findByExamIdAndStatusAndSeverity(examId, status, severity, pageable);
        }
        if (status != null) {
            return flagRepository.findByExamIdAndStatus(examId, status, pageable);
        }
        if (severity != null) {
            return flagRepository.findByExamIdAndSeverity(examId, severity, pageable);
        }
        return flagRepository.findByExamId(examId, pageable);
    }
}
