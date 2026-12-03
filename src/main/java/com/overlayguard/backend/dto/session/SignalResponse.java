package com.overlayguard.backend.dto.session;

import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record SignalResponse(
    UUID id,
    UUID sessionId,
    SignalType signalType,
    Severity severity,
    Map<String, Object> metadata,
    Instant timestamp,
    String batchId
) {}
