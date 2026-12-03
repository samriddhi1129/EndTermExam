package com.overlayguard.backend.dto.session;

import com.overlayguard.backend.dto.flag.FlagResponse;
import com.overlayguard.backend.entity.enums.SessionStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SessionTimelineResponse(
    UUID sessionId,
    UUID examId,
    String examTitle,
    UUID candidateId,
    String candidateUsername,
    SessionStatus status,
    Double cumulativeScore,
    Instant startedAt,
    Instant endedAt,
    List<SignalResponse> signals,
    List<FlagResponse> flags
) {}
