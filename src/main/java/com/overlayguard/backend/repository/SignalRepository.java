package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.Signal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SignalRepository extends JpaRepository<Signal, UUID> {

    List<Signal> findBySessionIdOrderByTimestampAsc(UUID sessionId);

    Page<Signal> findBySessionIdOrderByTimestampAsc(UUID sessionId, Pageable pageable);

    List<Signal> findBySessionIdAndBatchId(UUID sessionId, String batchId);
}
