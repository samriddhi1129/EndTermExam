package com.overlayguard.backend.dto.session;

import com.overlayguard.backend.entity.enums.SignalType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;

/**
 * Single first-party page-integrity signal reported by the browser monitoring module.
 * Client-supplied severity or score fields are intentionally excluded; scoring runs server-side.
 */
public record SignalEventRequest(
    @Size(max = 100, message = "clientEventId must not exceed 100 characters")
    String clientEventId,

    @NotNull(message = "signalType is required")
    SignalType signalType,

    @NotNull(message = "timestamp is required")
    Instant timestamp,

    Map<String, Object> metadata
) {}
