package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.Session;
import com.overlayguard.backend.entity.enums.SessionStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionRepository extends JpaRepository<Session, UUID> {

    @EntityGraph(attributePaths = {"exam", "candidate"})
    Optional<Session> findWithDetailsById(UUID id);

    boolean existsByExamIdAndCandidateIdAndStatus(UUID examId, UUID candidateId, SessionStatus status);

    @EntityGraph(attributePaths = {"exam", "candidate"})
    Page<Session> findByExamId(UUID examId, Pageable pageable);
}
