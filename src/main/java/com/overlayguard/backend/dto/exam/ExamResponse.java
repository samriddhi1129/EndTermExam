package com.overlayguard.backend.dto.exam;

import com.overlayguard.backend.entity.enums.ExamStatus;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record ExamResponse(
    UUID id,
    String title,
    String description,
    Instant startTime,
    Instant endTime,
    Integer duration,
    ExamStatus status,
    UUID createdById,
    Set<UUID> authorizedProctorIds,
    Instant createdAt,
    Instant updatedAt
) {}
