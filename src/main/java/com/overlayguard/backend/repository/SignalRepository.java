package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.Signal;
import com.overlayguard.backend.entity.enums.SignalType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SignalRepository extends JpaRepository<Signal, UUID> {

    List<Signal> findBySessionIdOrderByTimestampAsc(UUID sessionId);

    Page<Signal> findBySessionIdOrderByTimestampAsc(UUID sessionId, Pageable pageable);

    List<Signal> findBySessionIdAndBatchId(UUID sessionId, String batchId);

    boolean existsBySessionIdAndBatchId(UUID sessionId, String batchId);

    boolean existsBySessionIdAndSignalTypeAndTimestamp(UUID sessionId, SignalType signalType, Instant timestamp);

    @Query("select s.clientEventId from Signal s where s.session.id = :sessionId and s.clientEventId in :clientEventIds")
    Set<String> findExistingClientEventIds(
        @Param("sessionId") UUID sessionId,
        @Param("clientEventIds") Collection<String> clientEventIds
    );
}
