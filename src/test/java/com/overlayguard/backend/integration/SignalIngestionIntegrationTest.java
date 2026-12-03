package com.overlayguard.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.dto.session.SignalBatchRequest;
import com.overlayguard.backend.dto.session.SignalEventRequest;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Session;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.entity.enums.SessionStatus;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.FlagRepository;
import com.overlayguard.backend.repository.SessionRepository;
import com.overlayguard.backend.repository.SignalRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import com.overlayguard.backend.security.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SignalIngestionIntegrationTest {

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
    private SignalRepository signalRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private Session activeSession;
    private String ownerCandidateToken;
    private String otherCandidateToken;
    private String proctorToken;

    @BeforeEach
    void setUp() {
        User admin = createUser("sig_admin", Role.ADMIN);
        User proctor = createUser("sig_proctor", Role.PROCTOR);
        User ownerCandidate = createUser("sig_cand_owner", Role.CANDIDATE);
        User otherCandidate = createUser("sig_cand_other", Role.CANDIDATE);

        Exam exam = new Exam();
        exam.setTitle("Signal Ingestion Exam");
        exam.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        exam.setEndTime(Instant.now().plus(50, ChronoUnit.MINUTES));
        exam.setDuration(60);
        exam.setStatus(ExamStatus.ACTIVE);
        exam.setCreatedBy(admin);
        exam.setAuthorizedProctors(Set.of(proctor));
        exam = examRepository.save(exam);

        activeSession = new Session();
        activeSession.setExam(exam);
        activeSession.setCandidate(ownerCandidate);
        activeSession.setStartedAt(Instant.now().minus(5, ChronoUnit.MINUTES));
        activeSession.setStatus(SessionStatus.ACTIVE);
        activeSession.setCumulativeScore(0.0);
        activeSession = sessionRepository.save(activeSession);

        ownerCandidateToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(ownerCandidate));
        otherCandidateToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(otherCandidate));
        proctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(proctor));
    }

    @Test
    void shouldScoreSignalsServerSideAccumulateAndGenerateOrUpdateFlags() throws Exception {
        // Batch 1: VISIBILITY_HIDDEN (10) + BENIGN_DOM_UPDATE (0) -> cumulativeScore=10, LOW, no flag yet
        SignalBatchRequest batch1 = new SignalBatchRequest(
            "batch-001",
            List.of(
                new SignalEventRequest("evt-1", SignalType.VISIBILITY_HIDDEN, Instant.now(), Map.of("visibilityState", "hidden")),
                new SignalEventRequest("evt-2", SignalType.BENIGN_DOM_UPDATE, Instant.now().plusSeconds(1), Map.of())
            )
        );

        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(batch1)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.acceptedCount").value(2))
            .andExpect(jsonPath("$.data.duplicateCount").value(0))
            .andExpect(jsonPath("$.data.cumulativeScore").value(10.0))
            .andExpect(jsonPath("$.data.sessionSeverity").value("LOW"))
            .andExpect(jsonPath("$.data.flagTriggered").value(false));

        assertThat(flagRepository.findBySessionIdOrderByCreatedAtAsc(activeSession.getId())).isEmpty();

        // Batch 2: UNEXPECTED_OVERLAY (50) -> cumulativeScore=60, HIGH, flag created (OPEN)
        // Also ensure client-supplied "severity":"LOW" in raw JSON is ignored by server scoring
        String batch2Json = """
            {
              "batchId": "batch-002",
              "signals": [
                {
                  "clientEventId": "evt-3",
                  "signalType": "UNEXPECTED_OVERLAY",
                  "severity": "LOW",
                  "timestamp": "%s",
                  "metadata": {"elementCategory": "fixed-overlay", "zIndex": 9999}
                }
              ]
            }
            """.formatted(Instant.now().plusSeconds(5).toString());

        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(batch2Json))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.acceptedCount").value(1))
            .andExpect(jsonPath("$.data.cumulativeScore").value(60.0))
            .andExpect(jsonPath("$.data.sessionSeverity").value("HIGH"))
            .andExpect(jsonPath("$.data.flagTriggered").value(true))
            .andExpect(jsonPath("$.data.flagStatus").value("OPEN"))
            .andExpect(jsonPath("$.data.ingestedSignals[0].severity").value("HIGH"));

        // Batch 3: Additional UNEXPECTED_OVERLAY (50) -> cumulativeScore=110, CRITICAL, updates existing flag
        List<Flag> flags = flagRepository.findBySessionIdOrderByCreatedAtAsc(activeSession.getId());
        assertThat(flags).hasSize(1);
        Flag createdFlag = flags.get(0);
        createdFlag.setStatus(FlagStatus.UNDER_REVIEW);
        flagRepository.save(createdFlag);

        SignalBatchRequest batch3 = new SignalBatchRequest(
            "batch-003",
            List.of(
                new SignalEventRequest("evt-4", SignalType.UNEXPECTED_OVERLAY, Instant.now().plusSeconds(10), Map.of("elementCategory", "fullscreen-overlay"))
            )
        );

        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(batch3)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.cumulativeScore").value(110.0))
            .andExpect(jsonPath("$.data.sessionSeverity").value("CRITICAL"))
            .andExpect(jsonPath("$.data.flagTriggered").value(true))
            .andExpect(jsonPath("$.data.flagId").value(createdFlag.getId().toString()))
            .andExpect(jsonPath("$.data.flagStatus").value("UNDER_REVIEW"));

        // Session stays ACTIVE (never automatically terminated)
        Session reloaded = sessionRepository.findById(activeSession.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(SessionStatus.ACTIVE);
        assertThat(reloaded.getCumulativeScore()).isEqualTo(110.0);
        assertThat(signalRepository.findBySessionIdOrderByTimestampAsc(activeSession.getId())).hasSize(4);
    }

    @Test
    void shouldPreventDuplicateBatchAndDuplicateClientEventIdScoreInflation() throws Exception {
        SignalBatchRequest initial = new SignalBatchRequest(
            "batch-dup-1",
            List.of(
                new SignalEventRequest("dup-evt-1", SignalType.UNEXPECTED_OVERLAY, Instant.now(), Map.of()),
                new SignalEventRequest("dup-evt-1", SignalType.UNEXPECTED_OVERLAY, Instant.now(), Map.of())
            )
        );

        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initial)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.acceptedCount").value(1))
            .andExpect(jsonPath("$.data.duplicateCount").value(1))
            .andExpect(jsonPath("$.data.cumulativeScore").value(50.0));

        // Retry with same batchId -> idempotent, 0 accepted, score unchanged
        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initial)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.acceptedCount").value(0))
            .andExpect(jsonPath("$.data.duplicateCount").value(2))
            .andExpect(jsonPath("$.data.cumulativeScore").value(50.0));

        // Different batchId containing same clientEventId -> rejected as duplicate
        SignalBatchRequest newBatchSameEvent = new SignalBatchRequest(
            "batch-dup-2",
            List.of(
                new SignalEventRequest("dup-evt-1", SignalType.UNEXPECTED_OVERLAY, Instant.now(), Map.of())
            )
        );

        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(newBatchSameEvent)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.acceptedCount").value(0))
            .andExpect(jsonPath("$.data.duplicateCount").value(1))
            .andExpect(jsonPath("$.data.cumulativeScore").value(50.0));
    }

    @Test
    void shouldRejectOversizedBatchesProhibitedMetadataAndUnauthorizedSubmitters() throws Exception {
        // 1. Oversized batch (> 50) -> 400
        List<SignalEventRequest> oversized = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            oversized.add(new SignalEventRequest("over-" + i, SignalType.BENIGN_DOM_UPDATE, Instant.now().plusMillis(i), Map.of()));
        }
        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SignalBatchRequest("over-batch", oversized))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // 2. Prohibited privacy field -> 400
        SignalBatchRequest privacyViolation = new SignalBatchRequest(
            "priv-batch",
            List.of(new SignalEventRequest("priv-1", SignalType.VISIBILITY_HIDDEN, Instant.now(), Map.of("screenshot", "base64...")))
        );
        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(privacyViolation)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // 3. Another candidate or proctor cannot submit signals to someone else's session -> 403
        SignalBatchRequest validBatch = new SignalBatchRequest(
            "valid-batch",
            List.of(new SignalEventRequest("v-1", SignalType.VISIBILITY_HIDDEN, Instant.now(), Map.of()))
        );
        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, otherCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validBatch)))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, proctorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validBatch)))
            .andExpect(status().isForbidden());

        // 4. Empty signals array -> 400 validation error
        mockMvc.perform(post("/api/sessions/" + activeSession.getId() + "/signals")
                .header(HttpHeaders.AUTHORIZATION, ownerCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"batchId\":\"empty\",\"signals\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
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
