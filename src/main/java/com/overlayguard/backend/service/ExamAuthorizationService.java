package com.overlayguard.backend.service;

import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.AssignmentStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.exception.BadRequestException;
import com.overlayguard.backend.exception.ForbiddenOperationException;
import com.overlayguard.backend.repository.ExamAssignmentRepository;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Shared authorization helper enforcing exam-level monitoring and candidate visibility rules.
 */
@Service
public class ExamAuthorizationService {

    private final ExamRepository examRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final UserRepository userRepository;

    public ExamAuthorizationService(
        ExamRepository examRepository,
        ExamAssignmentRepository assignmentRepository,
        UserRepository userRepository
    ) {
        this.examRepository = examRepository;
        this.assignmentRepository = assignmentRepository;
        this.userRepository = userRepository;
    }

    public void verifyExamMonitoringAccess(UUID examId, CustomUserDetails actor) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (actor.getRole() == Role.PROCTOR) {
            boolean authorized = examRepository.existsByIdAndAuthorizedProctorsId(examId, actor.getId());
            if (!authorized) {
                throw new ForbiddenOperationException("Proctor is not authorized to monitor this examination");
            }
            return;
        }
        throw new ForbiddenOperationException("Candidates are not permitted to access monitoring data");
    }

    public void verifyCandidateAssigned(UUID examId, UUID candidateId) {
        boolean assigned = assignmentRepository.existsByExamIdAndCandidateIdAndStatusNot(
            examId, candidateId, AssignmentStatus.REVOKED
        );
        if (!assigned) {
            throw new ForbiddenOperationException("Candidate is not assigned to this examination");
        }
    }

    public Set<User> resolveProctors(Set<UUID> proctorIds) {
        if (proctorIds == null || proctorIds.isEmpty()) {
            return new HashSet<>();
        }
        List<User> proctors = userRepository.findAllByIdInAndRole(proctorIds, Role.PROCTOR);
        if (proctors.size() != proctorIds.size()) {
            throw new BadRequestException("One or more proctorIds do not exist or do not have PROCTOR role");
        }
        return new HashSet<>(proctors);
    }
}
