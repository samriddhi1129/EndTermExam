package com.overlayguard.backend.service;

import com.overlayguard.backend.dto.assignment.CreateAssignmentRequest;
import com.overlayguard.backend.dto.assignment.ExamAssignmentResponse;
import com.overlayguard.backend.dto.common.PagedResponse;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.ExamAssignment;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.AssignmentStatus;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.exception.BadRequestException;
import com.overlayguard.backend.exception.ConflictException;
import com.overlayguard.backend.exception.ResourceNotFoundException;
import com.overlayguard.backend.mapper.EntityMapper;
import com.overlayguard.backend.repository.ExamAssignmentRepository;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExamAssignmentService {

    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamAuthorizationService authorizationService;
    private final EntityMapper mapper;

    public ExamAssignmentService(
        ExamRepository examRepository,
        UserRepository userRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamAuthorizationService authorizationService,
        EntityMapper mapper
    ) {
        this.examRepository = examRepository;
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
        this.authorizationService = authorizationService;
        this.mapper = mapper;
    }

    @Transactional
    public ExamAssignmentResponse assignCandidate(UUID examId, CreateAssignmentRequest request) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new ResourceNotFoundException("Examination not found: " + examId));

        if (exam.getStatus() == ExamStatus.DEACTIVATED) {
            throw new BadRequestException("Cannot assign participants to a deactivated examination");
        }

        User candidate = userRepository.findById(request.candidateId())
            .orElseThrow(() -> new ResourceNotFoundException("Candidate user not found: " + request.candidateId()));

        if (candidate.getRole() != Role.CANDIDATE || !candidate.isActive()) {
            throw new BadRequestException("Target user must be an active CANDIDATE");
        }

        if (assignmentRepository.existsByExamIdAndCandidateId(examId, candidate.getId())) {
            throw new ConflictException("Candidate is already assigned to this examination");
        }

        ExamAssignment assignment = new ExamAssignment();
        assignment.setExam(exam);
        assignment.setCandidate(candidate);
        assignment.setStatus(AssignmentStatus.ASSIGNED);

        return mapper.toAssignmentResponse(assignmentRepository.save(assignment));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ExamAssignmentResponse> listAssignments(
        UUID examId,
        Pageable pageable,
        CustomUserDetails actor
    ) {
        if (!examRepository.existsById(examId)) {
            throw new ResourceNotFoundException("Examination not found: " + examId);
        }
        authorizationService.verifyExamMonitoringAccess(examId, actor);

        Page<ExamAssignment> assignments = assignmentRepository.findByExamId(examId, pageable);
        return PagedResponse.from(assignments.map(mapper::toAssignmentResponse));
    }
}
