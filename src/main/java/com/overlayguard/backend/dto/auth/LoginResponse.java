package com.overlayguard.backend.dto.auth;

public record LoginResponse(
    String accessToken,
    String tokenType,
    long expiresInMs,
    UserResponse user
) {}
