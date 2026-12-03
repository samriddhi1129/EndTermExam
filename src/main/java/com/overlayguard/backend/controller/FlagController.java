package com.overlayguard.backend.controller;

import com.overlayguard.backend.dto.common.ApiResponse;
import com.overlayguard.backend.dto.common.PagedResponse;
import com.overlayguard.backend.dto.flag.FlagResponse;
import com.overlayguard.backend.dto.flag.ReviewFlagRequest;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.security.SecurityUtils;
import com.overlayguard.backend.service.FlagService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class FlagController {

    private final FlagService flagService;
    private final SecurityUtils securityUtils;

    public FlagController(FlagService flagService, SecurityUtils securityUtils) {
        this.flagService = flagService;
        this.securityUtils = securityUtils;
    }

    @GetMapping("/exams/{id}/flags")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCTOR')")
    public ResponseEntity<ApiResponse<PagedResponse<FlagResponse>>> getExamFlags(
        @PathVariable UUID id,
        @RequestParam(required = false) FlagStatus status,
        @RequestParam(required = false) Severity severity,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<FlagResponse> flags = flagService.getExamFlags(
            id, status, severity, pageable, securityUtils.getCurrentUser()
        );
        return ResponseEntity.ok(ApiResponse.ok(flags));
    }

    @PatchMapping("/flags/{id}/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCTOR')")
    public ResponseEntity<ApiResponse<FlagResponse>> reviewFlag(
        @PathVariable UUID id,
        @Valid @RequestBody ReviewFlagRequest request
    ) {
        FlagResponse reviewed = flagService.reviewFlag(id, request, securityUtils.getCurrentUser());
        return ResponseEntity.ok(ApiResponse.ok("Flag review recorded", reviewed));
    }
}
