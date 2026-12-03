package com.overlayguard.backend.controller;

import com.overlayguard.backend.dto.common.ApiResponse;
import com.overlayguard.backend.dto.common.PagedResponse;
import com.overlayguard.backend.dto.exam.CreateExamRequest;
import com.overlayguard.backend.dto.exam.ExamResponse;
import com.overlayguard.backend.dto.exam.UpdateExamRequest;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.security.SecurityUtils;
import com.overlayguard.backend.service.ExamService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/exams")
public class ExamController {

    private final ExamService examService;
    private final SecurityUtils securityUtils;

    public ExamController(ExamService examService, SecurityUtils securityUtils) {
        this.examService = examService;
        this.securityUtils = securityUtils;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ExamResponse>> createExam(@Valid @RequestBody CreateExamRequest request) {
        ExamResponse created = examService.createExam(request, securityUtils.getCurrentUser());
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Examination created", created));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<ExamResponse>>> listExams(
        @RequestParam(required = false) ExamStatus status,
        @PageableDefault(size = 20, sort = "startTime", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ExamResponse> exams = examService.listExams(status, pageable, securityUtils.getCurrentUser());
        return ResponseEntity.ok(ApiResponse.ok(exams));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ExamResponse>> getExam(@PathVariable UUID id) {
        ExamResponse exam = examService.getExamById(id, securityUtils.getCurrentUser());
        return ResponseEntity.ok(ApiResponse.ok(exam));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ExamResponse>> updateExam(
        @PathVariable UUID id,
        @Valid @RequestBody UpdateExamRequest request
    ) {
        ExamResponse updated = examService.updateExam(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Examination updated", updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ExamResponse>> deactivateExam(@PathVariable UUID id) {
        ExamResponse deactivated = examService.deactivateExam(id);
        return ResponseEntity.ok(ApiResponse.ok("Examination deactivated", deactivated));
    }
}
