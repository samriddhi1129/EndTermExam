package com.overlayguard.backend.service;

import com.overlayguard.backend.dto.auth.LoginRequest;
import com.overlayguard.backend.dto.auth.LoginResponse;
import com.overlayguard.backend.dto.auth.UserResponse;
import com.overlayguard.backend.mapper.EntityMapper;
import com.overlayguard.backend.security.CustomUserDetails;
import com.overlayguard.backend.security.JwtService;
import com.overlayguard.backend.security.SecurityUtils;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final EntityMapper entityMapper;
    private final SecurityUtils securityUtils;

    public AuthService(
        AuthenticationManager authenticationManager,
        JwtService jwtService,
        EntityMapper entityMapper,
        SecurityUtils securityUtils
    ) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.entityMapper = entityMapper;
        this.securityUtils = securityUtils;
    }

    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(request.identifier(), request.password())
        );
        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        String token = jwtService.generateToken(principal);
        return new LoginResponse(
            token,
            "Bearer",
            jwtService.getExpirationMs(),
            entityMapper.toUserResponse(principal)
        );
    }

    public UserResponse getCurrentUser() {
        return entityMapper.toUserResponse(securityUtils.getCurrentUser());
    }
}
