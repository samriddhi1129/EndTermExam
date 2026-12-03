package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.enums.ExamStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamRepository extends JpaRepository<Exam, UUID> {

    @EntityGraph(attributePaths = {"authorizedProctors", "createdBy"})
    Optional<Exam> findWithDetailsById(UUID id);

    Page<Exam> findByStatus(ExamStatus status, Pageable pageable);

    Page<Exam> findDistinctByAuthorizedProctorsId(UUID proctorId, Pageable pageable);

    Page<Exam> findDistinctByAuthorizedProctorsIdAndStatus(UUID proctorId, ExamStatus status, Pageable pageable);

    Page<Exam> findDistinctByAssignmentsCandidateId(UUID candidateId, Pageable pageable);

    Page<Exam> findDistinctByAssignmentsCandidateIdAndStatus(UUID candidateId, ExamStatus status, Pageable pageable);

    boolean existsByIdAndAuthorizedProctorsId(UUID examId, UUID proctorId);
}
