package com.overlayguard.backend.dto.session;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Batch of first-party page-integrity signals submitted for an active session.
 */
public record SignalBatchRequest(
    @Size(max = 100, message = "batchId must not exceed 100 characters")
    String batchId,

    @NotEmpty(message = "signals batch must not be empty")
    @Valid
    List<SignalEventRequest> signals
) {}
