package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Severity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlagRepository extends JpaRepository<Flag, UUID> {

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    Optional<Flag> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    Page<Flag> findByExamId(UUID examId, Pageable pageable);

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    Page<Flag> findByExamIdAndStatus(UUID examId, FlagStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    Page<Flag> findByExamIdAndSeverity(UUID examId, Severity severity, Pageable pageable);

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    Page<Flag> findByExamIdAndStatusAndSeverity(UUID examId, FlagStatus status, Severity severity, Pageable pageable);

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    List<Flag> findBySessionIdOrderByCreatedAtAsc(UUID sessionId);

    @EntityGraph(attributePaths = {"session", "session.candidate", "exam"})
    Optional<Flag> findTopBySessionIdOrderByCreatedAtDesc(UUID sessionId);
}
