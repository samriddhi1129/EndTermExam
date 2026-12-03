package com.overlayguard.backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.dto.session.CreateSessionRequest;
import com.overlayguard.backend.entity.Exam;
import com.overlayguard.backend.entity.ExamAssignment;
import com.overlayguard.backend.entity.Flag;
import com.overlayguard.backend.entity.Signal;
import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.AssignmentStatus;
import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.entity.enums.FlagStatus;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import com.overlayguard.backend.repository.ExamAssignmentRepository;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.repository.FlagRepository;
import com.overlayguard.backend.repository.SessionRepository;
import com.overlayguard.backend.repository.SignalRepository;
import com.overlayguard.backend.repository.UserRepository;
import com.overlayguard.backend.security.CustomUserDetails;
import com.overlayguard.backend.security.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class SessionAndTimelineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private ExamAssignmentRepository assignmentRepository;

    @Autowired
    private SignalRepository signalRepository;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User admin;
    private User authProctor;
    private User unauthProctor;
    private User assignedCandidate;
    private User otherCandidate;
    private Exam activeExam;

    private String authProctorToken;
    private String unauthProctorToken;
    private String assignedCandidateToken;
    private String otherCandidateToken;

    @BeforeEach
    void setUp() {
        admin = createUser("sess_admin", Role.ADMIN);
        authProctor = createUser("sess_proctor_1", Role.PROCTOR);
        unauthProctor = createUser("sess_proctor_2", Role.PROCTOR);
        assignedCandidate = createUser("sess_cand_1", Role.CANDIDATE);
        otherCandidate = createUser("sess_cand_2", Role.CANDIDATE);

        activeExam = new Exam();
        activeExam.setTitle("Live Security Exam");
        activeExam.setDescription("Active exam window");
        activeExam.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        activeExam.setEndTime(Instant.now().plus(50, ChronoUnit.MINUTES));
        activeExam.setDuration(60);
        activeExam.setStatus(ExamStatus.ACTIVE);
        activeExam.setCreatedBy(admin);
        activeExam.setAuthorizedProctors(Set.of(authProctor));
        activeExam = examRepository.save(activeExam);

        ExamAssignment assignment = new ExamAssignment();
        assignment.setExam(activeExam);
        assignment.setCandidate(assignedCandidate);
        assignment.setStatus(AssignmentStatus.ASSIGNED);
        assignmentRepository.save(assignment);

        authProctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(authProctor));
        unauthProctorToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(unauthProctor));
        assignedCandidateToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(assignedCandidate));
        otherCandidateToken = "Bearer " + jwtService.generateToken(new CustomUserDetails(otherCandidate));
    }

    @Test
    void shouldStartSessionAndEnforceOwnershipAndTimelineAccess() throws Exception {
        // Assigned candidate starts session
        String sessionResponse = mockMvc.perform(post("/api/sessions")
                .header(HttpHeaders.AUTHORIZATION, assignedCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CreateSessionRequest(activeExam.getId()))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.status").value("ACTIVE"))
            .andExpect(jsonPath("$.data.candidateId").value(assignedCandidate.getId().toString()))
            .andReturn().getResponse().getContentAsString();

        UUID sessionId = UUID.fromString(
            objectMapper.readTree(sessionResponse).path("data").path("id").asText()
        );

        // Duplicate active session for same candidate & exam -> 409 Conflict
        mockMvc.perform(post("/api/sessions")
                .header(HttpHeaders.AUTHORIZATION, assignedCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CreateSessionRequest(activeExam.getId()))))
            .andExpect(status().isConflict());

        // Unassigned candidate cannot start session -> 403 Forbidden
        mockMvc.perform(post("/api/sessions")
                .header(HttpHeaders.AUTHORIZATION, otherCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CreateSessionRequest(activeExam.getId()))))
            .andExpect(status().isForbidden());

        // Proctor cannot start a candidate session -> 403 Forbidden
        mockMvc.perform(post("/api/sessions")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CreateSessionRequest(activeExam.getId()))))
            .andExpect(status().isForbidden());

        // Owner candidate can view own session
        mockMvc.perform(get("/api/sessions/" + sessionId)
                .header(HttpHeaders.AUTHORIZATION, assignedCandidateToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(sessionId.toString()));

        // Another candidate CANNOT view someone else's session -> 403 Forbidden
        mockMvc.perform(get("/api/sessions/" + sessionId)
                .header(HttpHeaders.AUTHORIZATION, otherCandidateToken))
            .andExpect(status().isForbidden());

        // Seed a first-party page-integrity signal & review cue flag for timeline verification
        com.overlayguard.backend.entity.Session entitySession = sessionRepository.findById(sessionId).orElseThrow();

        Signal signal = new Signal();
        signal.setSession(entitySession);
        signal.setSignalType(SignalType.DOM_OVERLAY_DETECTED);
        signal.setSeverity(Severity.HIGH);
        signal.setMetadata(Map.of("zIndex", 99999, "viewportCoverage", 0.35));
        signal.setTimestamp(Instant.now());
        signal.setBatchId("batch-001");
        signalRepository.save(signal);

        Flag flag = new Flag();
        flag.setSession(entitySession);
        flag.setExam(activeExam);
        flag.setScore(75.0);
        flag.setSeverity(Severity.HIGH);
        flag.setStatus(FlagStatus.OPEN);
        flagRepository.save(flag);

        // Authorized proctor can access session and timeline
        mockMvc.perform(get("/api/sessions/" + sessionId + "/timeline")
                .header(HttpHeaders.AUTHORIZATION, authProctorToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.signals[0].signalType").value("DOM_OVERLAY_DETECTED"))
            .andExpect(jsonPath("$.data.signals[0].metadata.zIndex").value(99999))
            .andExpect(jsonPath("$.data.flags[0].status").value("OPEN"));

        // Unauthorized proctor & candidate CANNOT access timeline -> 403
        mockMvc.perform(get("/api/sessions/" + sessionId + "/timeline")
                .header(HttpHeaders.AUTHORIZATION, unauthProctorToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/sessions/" + sessionId + "/timeline")
                .header(HttpHeaders.AUTHORIZATION, assignedCandidateToken))
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectStartingSessionForInactiveExamAndUnknownSession() throws Exception {
        Exam draftExam = new Exam();
        draftExam.setTitle("Draft Exam");
        draftExam.setStartTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        draftExam.setEndTime(Instant.now().plus(55, ChronoUnit.MINUTES));
        draftExam.setDuration(60);
        draftExam.setStatus(ExamStatus.DRAFT);
        draftExam.setCreatedBy(admin);
        draftExam = examRepository.save(draftExam);

        ExamAssignment draftAssign = new ExamAssignment();
        draftAssign.setExam(draftExam);
        draftAssign.setCandidate(assignedCandidate);
        draftAssign.setStatus(AssignmentStatus.ASSIGNED);
        assignmentRepository.save(draftAssign);

        mockMvc.perform(post("/api/sessions")
                .header(HttpHeaders.AUTHORIZATION, assignedCandidateToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CreateSessionRequest(draftExam.getId()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mockMvc.perform(get("/api/sessions/" + UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, authProctorToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("NOT_FOUND"));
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
