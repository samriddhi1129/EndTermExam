package com.overlayguard.backend.dto.session;

import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Severity;
import java.util.List;
import java.util.UUID;

/**
 * Response returned after ingesting and scoring a signal batch.
 */
public record SignalBatchResponse(
    String batchId,
    UUID sessionId,
    int acceptedCount,
    int duplicateCount,
    double cumulativeScore,
    Severity sessionSeverity,
    boolean flagTriggered,
    UUID flagId,
    FlagStatus flagStatus,
    List<SignalResponse> ingestedSignals
) {}
