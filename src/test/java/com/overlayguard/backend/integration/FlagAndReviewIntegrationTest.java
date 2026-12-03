package com.overlayguard.backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.dto.flag.ReviewFlagRequest;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Session;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.ReviewOutcome;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.entity.enums.SessionStatus;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.FlagRepository;
import com.overlayguard.backend.repository.SessionRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import com.overlayguard.backend.security.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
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
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FlagAndReviewIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private Exam exam;
    private Flag flag;
    private String authProctorToken;
    private String unauthProctorToken;
    private String candidateToken;

    @BeforeEach
    void setUp() {
        User admin = createUser("flag_admin", Role.ADMIN);
        User authProctor = createUser("flag_proctor_1", Role.PROCTOR);
        User unauthProctor = createUser("flag_proctor_2", Role.PROCTOR);
        User candidate = createUser("flag_candidate", Role.CANDIDATE);

        exam = new Exam();
        exam.setTitle("Flag Review Exam");
        exam.setStartTime(Instant.now().minus(15, ChronoUnit.MINUTES));
        exam.setEndTime(Instant.now().plus(45, ChronoUnit.MINUTES));
        exam.setDuration(60);
        exam.setStatus(ExamStatus.ACTIVE);
        exam.setCreatedBy(admin);
        exam.setAuthorizedProctors(Set.of(authProctor));
        exam = examRepository.save(exam);

        Session session = new Session();
        session.setExam(exam);
        session.setCandidate(candidate);
        session.setStartedAt(Instant.now().minus(10, ChronoUnit.MINUTES));
        session.setStatus(SessionStatus.ACTIVE);
        session.setCumulativeScore(62.5);
        session = sessionRepository.save(session);

        flag = new Flag();
        flag.setExam(exam);
        flag.setSession(session);
        flag.setScore(62.5);
        flag.setSeverity(Severity.MEDIUM);
        flag.setStatus(FlagStatus.OPEN);
        flag = flagRepository.save(flag);

        authProctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(authProctor));
        unauthProctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(unauthProctor));
        candidateToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(candidate));
    }

    @Test
    void shouldListFlagsAndRecordProctorReview() throws Exception {
        mockMvc.perform(get("/api/exams/" + exam.getId() + "/flags")
                .param("status", "OPEN")
                .param("severity", "MEDIUM")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(flag.getId().toString()))
            .andExpect(jsonPath("$.data.content[0].severity").value("MEDIUM"));

        ReviewFlagRequest reviewReq = new ReviewFlagRequest(
            "Observed brief floating overlay banner; requested follow-up confirmation.",
            ReviewOutcome.REQUIRES_FOLLOW_UP,
            FlagStatus.UNDER_REVIEW
        );

        mockMvc.perform(patch("/api/flags/" + flag.getId() + "/review")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reviewReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"))
            .andExpect(jsonPath("$.data.reviews[0].reviewOutcome").value("REQUIRES_FOLLOW_UP"))
            .andExpect(jsonPath("$.data.reviews[0].reviewerUsername").value("flag_proctor_1"));
    }

    @Test
    void shouldValidateReviewRequestAndRejectUnauthorizedReviewers() throws Exception {
        ReviewFlagRequest invalidReq = new ReviewFlagRequest("   ", null, null);

        mockMvc.perform(patch("/api/flags/" + flag.getId() + "/review")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidReq)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.fieldErrors.reviewNotes").exists())
            .andExpect(jsonPath("$.fieldErrors.reviewOutcome").exists())
            .andExpect(jsonPath("$.fieldErrors.status").exists());

        ReviewFlagRequest validReq = new ReviewFlagRequest(
            "Unauthorized attempt",
            ReviewOutcome.FALSE_POSITIVE,
            FlagStatus.DISMISSED
        );

        mockMvc.perform(patch("/api/flags/" + flag.getId() + "/review")
                .header(HttpHeaders.AUTHORIZATION, unauthProctorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validReq)))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/flags/" + flag.getId() + "/review")
                .header(HttpHeaders.AUTHORIZATION, candidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validReq)))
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
