package com.overlayguard.backend.dto.assignment;

import com.overlayguard.backend.entity.enums.AssignmentStatus;
import java.time.Instant;
import java.util.UUID;

public record ExamAssignmentResponse(
    UUID id,
    UUID examId,
    UUID candidateId,
    String candidateUsername,
    String candidateFullName,
    String candidateEmail,
    Instant assignedAt,
    AssignmentStatus status
) {}
