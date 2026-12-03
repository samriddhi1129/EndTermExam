package com.overlayguard.backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.dto.assignment.CreateAssignmentRequest;
import com.overlayguard.backend.dto.exam.CreateExamRequest;
import com.overlayguard.backend.dto.exam.UpdateExamRequest;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import com.overlayguard.backend.security.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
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
class ExamAndAssignmentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User admin;
    private User authorizedProctor;
    private User unauthorizedProctor;
    private User candidate;
    private String adminToken;
    private String authProctorToken;
    private String unauthProctorToken;
    private String candidateToken;

    @BeforeEach
    void setUp() {
        admin = createUser("exam_admin", Role.ADMIN);
        authorizedProctor = createUser("exam_proctor_1", Role.PROCTOR);
        unauthorizedProctor = createUser("exam_proctor_2", Role.PROCTOR);
        candidate = createUser("exam_candidate_1", Role.CANDIDATE);

        adminToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(admin));
        authProctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(authorizedProctor));
        unauthProctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(unauthorizedProctor));
        candidateToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(candidate));
    }

    @Test
    void shouldCreateEditAndDeactivateExamAsAdmin() throws Exception {
        Instant start = Instant.now().plus(1, ChronoUnit.HOURS);
        Instant end = start.plus(2, ChronoUnit.HOURS);

        CreateExamRequest createReq = new CreateExamRequest(
            "Operating Systems Midterm",
            "Controlled demo exam",
            start,
            end,
            90,
            ExamStatus.SCHEDULED,
            Set.of(authorizedProctor.getId())
        );

        MvcResult result = mockMvc.perform(post("/api/exams")
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.title").value("Operating Systems Midterm"))
            .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
            .andReturn();

        String examId = objectMapper.readTree(result.getResponse().getContentAsString())
            .path("data").path("id").asText();

        UpdateExamRequest updateReq = new UpdateExamRequest(
            "Operating Systems Midterm (Updated)",
            null,
            null,
            null,
            120,
            ExamStatus.ACTIVE,
            null
        );

        mockMvc.perform(patch("/api/exams/" + examId)
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("Operating Systems Midterm (Updated)"))
            .andExpect(jsonPath("$.data.duration").value(120))
            .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(delete("/api/exams/" + examId)
                .header(HttpHeaders.AUTHORIZATION, adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("DEACTIVATED"));
    }

    @Test
    void shouldRejectInvalidExamPayloadsAndUnauthorizedCreators() throws Exception {
        Instant now = Instant.now();
        CreateExamRequest invalidTimeRange = new CreateExamRequest(
            "",
            "Invalid",
            now.plus(2, ChronoUnit.HOURS),
            now.plus(1, ChronoUnit.HOURS),
            -10,
            ExamStatus.DRAFT,
            null
        );

        mockMvc.perform(post("/api/exams")
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidTimeRange)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.fieldErrors.title").exists())
            .andExpect(jsonPath("$.fieldErrors.duration").exists());

        CreateExamRequest validReq = new CreateExamRequest(
            "Valid Exam",
            "Desc",
            now.plus(1, ChronoUnit.HOURS),
            now.plus(2, ChronoUnit.HOURS),
            60,
            ExamStatus.DRAFT,
            null
        );

        mockMvc.perform(post("/api/exams")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validReq)))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/exams")
                .header(HttpHeaders.AUTHORIZATION, candidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validReq)))
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldAssignCandidateAndEnforceAuthorizationOnAssignmentsAndExamAccess() throws Exception {
        Instant start = Instant.now().plus(1, ChronoUnit.HOURS);
        CreateExamRequest createReq = new CreateExamRequest(
            "Algorithms Final",
            "Controlled demo",
            start,
            start.plus(2, ChronoUnit.HOURS),
            90,
            ExamStatus.ACTIVE,
            Set.of(authorizedProctor.getId())
        );

        String examId = objectMapper.readTree(
            mockMvc.perform(post("/api/exams")
                    .header(HttpHeaders.AUTHORIZATION, adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()
        ).path("data").path("id").asText();

        CreateAssignmentRequest assignReq = new CreateAssignmentRequest(candidate.getId());
        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(assignReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.candidateId").value(candidate.getId().toString()))
            .andExpect(jsonPath("$.data.status").value("ASSIGNED"));

        // Duplicate assignment -> 409 Conflict
        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(assignReq)))
            .andExpect(status().isConflict());

        // Non-candidate assignment -> 400 Bad Request
        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CreateAssignmentRequest(authorizedProctor.getId()))))
            .andExpect(status().isBadRequest());

        // Authorized proctor can view exam & assignments
        mockMvc.perform(get("/api/exams/" + examId)
                .header(HttpHeaders.AUTHORIZATION, authProctorToken))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/exams/" + examId + "/assignments")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].candidateUsername").value("exam_candidate_1"));

        // Unauthorized proctor cannot view exam or assignments
        mockMvc.perform(get("/api/exams/" + examId)
                .header(HttpHeaders.AUTHORIZATION, unauthProctorToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/exams/" + examId + "/assignments")
                .header(HttpHeaders.AUTHORIZATION, unauthProctorToken))
            .andExpect(status().isForbidden());

        // Candidate can view assigned exam, sees only assigned exams in list, but cannot view assignments list
        mockMvc.perform(get("/api/exams")
                .header(HttpHeaders.AUTHORIZATION, candidateToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(get("/api/exams/" + examId)
                .header(HttpHeaders.AUTHORIZATION, candidateToken))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/exams/" + examId + "/assignments")
                .header(HttpHeaders.AUTHORIZATION, candidateToken))
            .andExpect(status().isForbidden());
    }

    private User createUser(String username, Role role) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(username + "@overlayguard.local");
        u.setFullName(username + " Full");
        u.setRole(role);
        u.setActive(true);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        return userRepository.save(u);
    }
}
