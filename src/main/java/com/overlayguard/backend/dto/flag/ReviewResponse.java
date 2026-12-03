package com.overlayguard.backend.dto.flag;

import com.overlayguard.backend.entity.enums.ReviewOutcome;
import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(
    UUID id,
    UUID flagId,
    UUID reviewerId,
    String reviewerUsername,
    String reviewerFullName,
    String reviewNotes,
    ReviewOutcome reviewOutcome,
    Instant reviewedAt
) {}
