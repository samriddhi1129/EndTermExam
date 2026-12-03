package com.overlayguard.backend.dto.assignment;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateAssignmentRequest(
    @NotNull(message = "candidateId is required")
    UUID candidateId
) {}
