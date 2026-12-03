package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.ExamAssignment;
import com.overlayguard.backend.entity.enums.AssignmentStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamAssignmentRepository extends JpaRepository<ExamAssignment, UUID> {

    @EntityGraph(attributePaths = {"candidate", "exam"})
    Page<ExamAssignment> findByExamId(UUID examId, Pageable pageable);

    Optional<ExamAssignment> findByExamIdAndCandidateId(UUID examId, UUID candidateId);

    boolean existsByExamIdAndCandidateId(UUID examId, UUID candidateId);

    boolean existsByExamIdAndCandidateIdAndStatusNot(UUID examId, UUID candidateId, AssignmentStatus status);
}
