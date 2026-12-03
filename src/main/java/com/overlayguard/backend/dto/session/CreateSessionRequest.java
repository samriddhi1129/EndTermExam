package com.overlayguard.backend.dto.session;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateSessionRequest(
    @NotNull(message = "examId is required")
    UUID examId
) {}
