package com.overlayguard.backend.repository;

import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.Role;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    List<User> findAllByIdInAndRole(Collection<UUID> ids, Role role);
}
