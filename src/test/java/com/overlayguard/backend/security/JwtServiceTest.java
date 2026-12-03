package com.overlayguard.backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.Role;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private JwtService jwtService;
    private CustomUserDetails userDetails;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret("unit-test-secret-key-at-least-32-bytes-long-123456");
        props.setExpirationMs(3600000L);
        props.setIssuer("test-issuer");

        jwtService = new JwtService(props, new ObjectMapper());
        jwtService.init();

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("proctor_alice");
        user.setEmail("alice@overlayguard.local");
        user.setFullName("Alice Proctor");
        user.setPasswordHash("hashed");
        user.setRole(Role.PROCTOR);
        user.setActive(true);
        userDetails = new CustomUserDetails(user);
    }

    @Test
    void shouldGenerateAndValidateJwtToken() {
        String token = jwtService.generateToken(userDetails);

        Optional<JwtService.JwtPrincipal> parsed = jwtService.parseAndValidate(token);
        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(userDetails.getId());
        assertThat(parsed.get().username()).isEqualTo("proctor_alice");
        assertThat(parsed.get().role()).isEqualTo(Role.PROCTOR);
    }

    @Test
    void shouldRejectTamperedSignature() {
        String token = jwtService.generateToken(userDetails);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThat(jwtService.parseAndValidate(tampered)).isEmpty();
    }

    @Test
    void shouldRejectExpiredToken() {
        JwtProperties expiredProps = new JwtProperties();
        expiredProps.setSecret("unit-test-secret-key-at-least-32-bytes-long-123456");
        expiredProps.setExpirationMs(-1000L);
        expiredProps.setIssuer("test-issuer");

        JwtService expiredJwtService = new JwtService(expiredProps, new ObjectMapper());
        expiredJwtService.init();
        String token = expiredJwtService.generateToken(userDetails);

        assertThat(jwtService.parseAndValidate(token)).isEmpty();
    }
}
