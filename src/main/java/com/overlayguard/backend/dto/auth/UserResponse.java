package com.overlayguard.backend.dto.auth;

import com.overlayguard.backend.entity.enums.Role;
import java.util.UUID;

public record UserResponse(
    UUID id,
    String username,
    String email,
    String fullName,
    Role role,
    boolean active
) {}
