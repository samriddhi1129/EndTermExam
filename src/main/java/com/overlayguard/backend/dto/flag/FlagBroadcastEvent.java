package com.overlayguard.backend.dto.flag;

import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Real-time STOMP payload broadcast to authorized proctors on /topic/exams/{examId}/flags.
 * Represents a human-review cue only, never a determination of misconduct.
 */
public record FlagBroadcastEvent(
    UUID examId,
    UUID sessionId,
    UUID flagId,
    List<SignalType> signalTypes,
    double score,
    Severity severity,
    FlagStatus status,
    Instant timestamp,
    boolean reviewCueOnly
) {}
