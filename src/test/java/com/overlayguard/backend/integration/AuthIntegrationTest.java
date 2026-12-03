package com.overlayguard.backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.dto.auth.LoginRequest;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        User admin = new User();
        admin.setUsername("auth_admin");
        admin.setEmail("auth_admin@overlayguard.local");
        admin.setFullName("Auth Admin");
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setPasswordHash(passwordEncoder.encode("Secret123!"));
        userRepository.save(admin);

        User inactive = new User();
        inactive.setUsername("disabled_user");
        inactive.setEmail("disabled@overlayguard.local");
        inactive.setFullName("Disabled User");
        inactive.setRole(Role.CANDIDATE);
        inactive.setActive(false);
        inactive.setPasswordHash(passwordEncoder.encode("Secret123!"));
        userRepository.save(inactive);
    }

    @Test
    void shouldAuthenticateWithUsernameAndAccessMeEndpoint() throws Exception {
        LoginRequest req = new LoginRequest("auth_admin", "Secret123!");
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
            .andReturn();

        JsonNode root = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = root.path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username").value("auth_admin"))
            .andExpect(jsonPath("$.data.role").value("ADMIN"));
    }

    @Test
    void shouldAuthenticateWithEmail() throws Exception {
        LoginRequest req = new LoginRequest("auth_admin@overlayguard.local", "Secret123!");
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void shouldRejectInvalidPasswordAndInactiveAccount() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("auth_admin", "WrongPassword"))))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("disabled_user", "Secret123!"))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectUnauthenticatedAndInvalidTokenRequests() throws Exception {
        mockMvc.perform(get("/api/exams"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/exams")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
            .andExpect(status().isUnauthorized());
    }
}
