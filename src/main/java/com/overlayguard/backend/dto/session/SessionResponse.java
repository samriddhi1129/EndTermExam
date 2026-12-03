package com.overlayguard.backend.dto.session;

import com.overlayguard.backend.entity.enums.SessionStatus;
import java.time.Instant;
import java.util.UUID;

public record SessionResponse(
    UUID id,
    UUID examId,
    String examTitle,
    UUID candidateId,
    String candidateUsername,
    String candidateFullName,
    Instant startedAt,
    Instant endedAt,
    SessionStatus status,
    Double cumulativeScore,
    Instant createdAt,
    Instant updatedAt
) {}
