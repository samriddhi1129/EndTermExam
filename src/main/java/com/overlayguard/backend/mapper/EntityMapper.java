package com.overlayguard.backend.mapper;

import com.overlayguard.backend.dto.assignment.ExamAssignmentResponse;
import com.overlayguard.backend.dto.auth.UserResponse;
import com.overlayguard.backend.dto.exam.ExamResponse;
import com.overlayguard.backend.dto.flag.FlagResponse;
import com.overlayguard.backend.dto.flag.ReviewResponse;
import com.overlayguard.backend.dto.session.SessionResponse;
import com.overlayguard.backend.dto.session.SignalResponse;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.ExamAssignment;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Review;
import com.overlayguard.backend.entity.Session;
import com.overlayguard.backend.entity.Signal;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.security.CustomUserDetails;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Maps domain entities to API DTOs without triggering unintended lazy loads.
 */
@Component
public class EntityMapper {

    public UserResponse toUserResponse(User user) {
        return new UserResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getFullName(),
            user.getRole(),
            user.isActive()
        );
    }

    public UserResponse toUserResponse(CustomUserDetails user) {
        return new UserResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getFullName(),
            user.getRole(),
            user.isEnabled()
        );
    }

    public ExamResponse toExamResponse(Exam exam, boolean includeProctorIds) {
        Set<UUID> proctorIds = includeProctorIds && exam.getAuthorizedProctors() != null
            ? exam.getAuthorizedProctors().stream().map(User::getId).collect(Collectors.toSet())
            : Set.of();
        return new ExamResponse(
            exam.getId(),
            exam.getTitle(),
            exam.getDescription(),
            exam.getStartTime(),
            exam.getEndTime(),
            exam.getDuration(),
            exam.getStatus(),
            exam.getCreatedBy() != null ? exam.getCreatedBy().getId() : null,
            proctorIds,
            exam.getCreatedAt(),
            exam.getUpdatedAt()
        );
    }

    public ExamAssignmentResponse toAssignmentResponse(ExamAssignment assignment) {
        User candidate = assignment.getCandidate();
        return new ExamAssignmentResponse(
            assignment.getId(),
            assignment.getExam().getId(),
            candidate.getId(),
            candidate.getUsername(),
            candidate.getFullName(),
            candidate.getEmail(),
            assignment.getAssignedAt(),
            assignment.getStatus()
        );
    }

    public SessionResponse toSessionResponse(Session session) {
        return new SessionResponse(
            session.getId(),
            session.getExam().getId(),
            session.getExam().getTitle(),
            session.getCandidate().getId(),
            session.getCandidate().getUsername(),
            session.getCandidate().getFullName(),
            session.getStartedAt(),
            session.getEndedAt(),
            session.getStatus(),
            session.getCumulativeScore(),
            session.getCreatedAt(),
            session.getUpdatedAt()
        );
    }

    public SignalResponse toSignalResponse(Signal signal) {
        return new SignalResponse(
            signal.getId(),
            signal.getSession().getId(),
            signal.getSignalType(),
            signal.getSeverity(),
            signal.getMetadata(),
            signal.getTimestamp(),
            signal.getBatchId()
        );
    }

    public ReviewResponse toReviewResponse(Review review) {
        User reviewer = review.getReviewer();
        return new ReviewResponse(
            review.getId(),
            review.getFlag().getId(),
            reviewer.getId(),
            reviewer.getUsername(),
            reviewer.getFullName(),
            review.getReviewNotes(),
            review.getReviewOutcome(),
            review.getReviewedAt()
        );
    }

    public FlagResponse toFlagResponse(Flag flag, List<Review> reviews) {
        User candidate = flag.getSession().getCandidate();
        List<ReviewResponse> reviewResponses = reviews.stream()
            .map(this::toReviewResponse)
            .toList();
        return new FlagResponse(
            flag.getId(),
            flag.getSession().getId(),
            flag.getExam().getId(),
            candidate.getId(),
            candidate.getUsername(),
            flag.getScore(),
            flag.getSeverity(),
            flag.getStatus(),
            reviewResponses,
            flag.getCreatedAt(),
            flag.getUpdatedAt()
        );
    }
}
