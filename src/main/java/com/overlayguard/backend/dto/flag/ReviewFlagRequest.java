package com.overlayguard.backend.dto.flag;

import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.ReviewOutcome;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewFlagRequest(
    @NotBlank(message = "reviewNotes are required")
    @Size(max = 2000, message = "reviewNotes must not exceed 2000 characters")
    String reviewNotes,

    @NotNull(message = "reviewOutcome is required")
    ReviewOutcome reviewOutcome,

    @NotNull(message = "status is required")
    FlagStatus status
) {}
