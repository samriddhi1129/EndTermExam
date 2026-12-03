package com.overlayguard.backend.controller;

import com.overlayguard.backend.dto.assignment.CreateAssignmentRequest;
import com.overlayguard.backend.dto.assignment.ExamAssignmentResponse;
import com.overlayguard.backend.dto.common.ApiResponse;
import com.overlayguard.backend.dto.common.PagedResponse;
import com.overlayguard.backend.security.SecurityUtils;
import com.overlayguard.backend.service.ExamAssignmentService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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
@RequestMapping("/api/exams/{id}/assignments")
public class ExamAssignmentController {

    private final ExamAssignmentService assignmentService;
    private final SecurityUtils securityUtils;

    public ExamAssignmentController(ExamAssignmentService assignmentService, SecurityUtils securityUtils) {
        this.assignmentService = assignmentService;
        this.securityUtils = securityUtils;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ExamAssignmentResponse>> assignCandidate(
        @PathVariable UUID id,
        @Valid @RequestBody CreateAssignmentRequest request
    ) {
        ExamAssignmentResponse created = assignmentService.assignCandidate(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Candidate assigned to examination", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCTOR')")
    public ResponseEntity<ApiResponse<PagedResponse<ExamAssignmentResponse>>> listAssignments(
        @PathVariable UUID id,
        @PageableDefault(size = 20, sort = "assignedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ExamAssignmentResponse> assignments = assignmentService.listAssignments(
            id, pageable, securityUtils.getCurrentUser()
        );
        return ResponseEntity.ok(ApiResponse.ok(assignments));
    }
}
