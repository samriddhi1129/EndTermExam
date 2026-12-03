package com.overlayguard.backend.dto.flag;

import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Severity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FlagResponse(
    UUID id,
    UUID sessionId,
    UUID examId,
    UUID candidateId,
    String candidateUsername,
    Double score,
    Severity severity,
    FlagStatus status,
    List<ReviewResponse> reviews,
    Instant createdAt,
    Instant updatedAt
) {}
