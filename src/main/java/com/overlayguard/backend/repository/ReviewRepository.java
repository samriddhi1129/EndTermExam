package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.Review;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    @EntityGraph(attributePaths = {"reviewer"})
    List<Review> findByFlagIdOrderByReviewedAtDesc(UUID flagId);

    @EntityGraph(attributePaths = {"reviewer", "flag"})
    List<Review> findByFlagIdInOrderByReviewedAtDesc(Collection<UUID> flagIds);
}
