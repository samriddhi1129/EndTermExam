package com.overlayguard.backend.controller;

import com.overlayguard.backend.dto.common.ApiResponse;
import com.overlayguard.backend.dto.session.CreateSessionRequest;
import com.overlayguard.backend.dto.session.SessionResponse;
import com.overlayguard.backend.dto.session.SessionTimelineResponse;
import com.overlayguard.backend.dto.session.SignalBatchRequest;
import com.overlayguard.backend.dto.session.SignalBatchResponse;
import com.overlayguard.backend.security.SecurityUtils;
import com.overlayguard.backend.service.SessionService;
import com.overlayguard.backend.service.SignalIngestionService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService sessionService;
    private final SignalIngestionService signalIngestionService;
    private final SecurityUtils securityUtils;

    public SessionController(
        SessionService sessionService,
        SignalIngestionService signalIngestionService,
        SecurityUtils securityUtils
    ) {
        this.sessionService = sessionService;
        this.signalIngestionService = signalIngestionService;
        this.securityUtils = securityUtils;
    }

    @PostMapping
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<ApiResponse<SessionResponse>> startSession(
        @Valid @RequestBody CreateSessionRequest request
    ) {
        SessionResponse session = sessionService.startSession(request, securityUtils.getCurrentUser());
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Examination session started", session));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SessionResponse>> getSession(@PathVariable UUID id) {
        SessionResponse session = sessionService.getSession(id, securityUtils.getCurrentUser());
        return ResponseEntity.ok(ApiResponse.ok(session));
    }

    @PostMapping("/{id}/signals")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<ApiResponse<SignalBatchResponse>> ingestSignals(
        @PathVariable UUID id,
        @Valid @RequestBody SignalBatchRequest request
    ) {
        SignalBatchResponse result = signalIngestionService.ingestBatch(id, request, securityUtils.getCurrentUser());
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Signal batch processed", result));
    }

    @GetMapping("/{id}/timeline")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCTOR')")
    public ResponseEntity<ApiResponse<SessionTimelineResponse>> getSessionTimeline(@PathVariable UUID id) {
        SessionTimelineResponse timeline = sessionService.getSessionTimeline(id, securityUtils.getCurrentUser());
        return ResponseEntity.ok(ApiResponse.ok(timeline));
    }
}
