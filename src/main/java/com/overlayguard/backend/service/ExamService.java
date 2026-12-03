package com.overlayguard.backend.service;

import com.overlayguard.backend.dto.common.PagedResponse;
import com.overlayguard.backend.dto.exam.CreateExamRequest;
import com.overlayguard.backend.dto.exam.ExamResponse;
import com.overlayguard.backend.dto.exam.UpdateExamRequest;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.exception.BadRequestException;
import com.overlayguard.backend.exception.ForbiddenOperationException;
import com.overlayguard.backend.exception.ResourceNotFoundException;
import com.overlayguard.backend.mapper.EntityMapper;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExamService {

    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final ExamAuthorizationService authorizationService;
    private final EntityMapper mapper;

    public ExamService(
        ExamRepository examRepository,
        UserRepository userRepository,
        ExamAuthorizationService authorizationService,
        EntityMapper mapper
    ) {
        this.examRepository = examRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.mapper = mapper;
    }

    @Transactional
    public ExamResponse createExam(CreateExamRequest request, CustomUserDetails actor) {
        Exam exam = new Exam();
        exam.setTitle(request.title().trim());
        exam.setDescription(request.description());
        exam.setStartTime(request.startTime());
        exam.setEndTime(request.endTime());
        exam.setDuration(request.duration());
        exam.setStatus(request.status() != null ? request.status() : ExamStatus.DRAFT);
        exam.setCreatedBy(userRepository.getReferenceById(actor.getId()));
        if (request.proctorIds() != null) {
            exam.setAuthorizedProctors(authorizationService.resolveProctors(request.proctorIds()));
        }
        Exam saved = examRepository.save(exam);
        return mapper.toExamResponse(saved, true);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ExamResponse> listExams(
        ExamStatus status,
        Pageable pageable,
        CustomUserDetails actor
    ) {
        Page<Exam> page = switch (actor.getRole()) {
            case ADMIN -> status != null
                ? examRepository.findByStatus(status, pageable)
                : examRepository.findAll(pageable);
            case PROCTOR -> status != null
                ? examRepository.findDistinctByAuthorizedProctorsIdAndStatus(actor.getId(), status, pageable)
                : examRepository.findDistinctByAuthorizedProctorsId(actor.getId(), pageable);
            case CANDIDATE -> status != null
                ? examRepository.findDistinctByAssignmentsCandidateIdAndStatus(actor.getId(), status, pageable)
                : examRepository.findDistinctByAssignmentsCandidateId(actor.getId(), pageable);
        };
        return PagedResponse.from(page.map(exam -> mapper.toExamResponse(exam, false)));
    }

    @Transactional(readOnly = true)
    public ExamResponse getExamById(UUID examId, CustomUserDetails actor) {
        Exam exam = examRepository.findWithDetailsById(examId)
            .orElseThrow(() -> new ResourceNotFoundException("Examination not found: " + examId));

        if (actor.getRole() == Role.PROCTOR) {
            boolean authorized = exam.getAuthorizedProctors().stream()
                .anyMatch(p -> p.getId().equals(actor.getId()));
            if (!authorized) {
                throw new ForbiddenOperationException("Proctor is not authorized to view this examination");
            }
        } else if (actor.getRole() == Role.CANDIDATE) {
            authorizationService.verifyCandidateAssigned(examId, actor.getId());
        }

        boolean includeProctorIds = actor.getRole() != Role.CANDIDATE;
        return mapper.toExamResponse(exam, includeProctorIds);
    }

    @Transactional
    public ExamResponse updateExam(UUID examId, UpdateExamRequest request) {
        Exam exam = examRepository.findWithDetailsById(examId)
            .orElseThrow(() -> new ResourceNotFoundException("Examination not found: " + examId));

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("Title must not be blank");
            }
            exam.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            exam.setDescription(request.description());
        }

        Instant newStart = request.startTime() != null ? request.startTime() : exam.getStartTime();
        Instant newEnd = request.endTime() != null ? request.endTime() : exam.getEndTime();
        if (!newEnd.isAfter(newStart)) {
            throw new BadRequestException("Exam endTime must be strictly after startTime");
        }
        exam.setStartTime(newStart);
        exam.setEndTime(newEnd);

        if (request.duration() != null) {
            exam.setDuration(request.duration());
        }
        if (request.status() != null) {
            exam.setStatus(request.status());
        }
        if (request.proctorIds() != null) {
            exam.setAuthorizedProctors(authorizationService.resolveProctors(request.proctorIds()));
        }

        Exam updated = examRepository.save(exam);
        return mapper.toExamResponse(updated, true);
    }

    @Transactional
    public ExamResponse deactivateExam(UUID examId) {
        Exam exam = examRepository.findWithDetailsById(examId)
            .orElseThrow(() -> new ResourceNotFoundException("Examination not found: " + examId));
        exam.setStatus(ExamStatus.DEACTIVATED);
        return mapper.toExamResponse(examRepository.save(exam), true);
    }
}
