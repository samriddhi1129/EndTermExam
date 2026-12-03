package com.overlayguard.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.overlayguard.backend.dto.flag.FlagBroadcastEvent;
import com.overlayguard.backend.dto.session.SignalBatchRequest;
import com.overlayguard.backend.dto.session.SignalEventRequest;
import com.overlayguard.backend.entity.Exam;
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
import java.lang.reflect.Type;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketStompIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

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

    private Exam exam;
    private Session session;
    private User authProctor;
    private User unauthProctor;
    private User candidate;
    private String authProctorJwt;
    private String unauthProctorJwt;
    private String candidateJwt;

    @BeforeEach
    void setUp() {
        User admin = createUser("ws_admin", Role.ADMIN);
        authProctor = createUser("ws_proctor_auth", Role.PROCTOR);
        unauthProctor = createUser("ws_proctor_unauth", Role.PROCTOR);
        candidate = createUser("ws_candidate", Role.CANDIDATE);

        exam = new Exam();
        exam.setTitle("WebSocket Real-Time Exam");
        exam.setStartTime(Instant.now().minus(10, ChronoUnit.MINUTES));
        exam.setEndTime(Instant.now().plus(50, ChronoUnit.MINUTES));
        exam.setDuration(60);
        exam.setStatus(ExamStatus.ACTIVE);
        exam.setCreatedBy(admin);
        exam.setAuthorizedProctors(Set.of(authProctor));
        exam = examRepository.save(exam);

        session = new Session();
        session.setExam(exam);
        session.setCandidate(candidate);
        session.setStartedAt(Instant.now().minus(5, ChronoUnit.MINUTES));
        session.setStatus(SessionStatus.ACTIVE);
        session.setCumulativeScore(0.0);
        session = sessionRepository.save(session);

        authProctorJwt = jwtService.generateToken(new CustomUserDetails(authProctor));
        unauthProctorJwt = jwtService.generateToken(new CustomUserDetails(unauthProctor));
        candidateJwt = jwtService.generateToken(new CustomUserDetails(candidate));
    }

    @AfterEach
    void cleanUp() {
        flagRepository.deleteAll();
        signalRepository.deleteAll();
        sessionRepository.deleteAll();
        examRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void shouldDeliverRealTimeFlagEventToAuthorizedProctorOnly() throws Exception {
        WebSocketStompClient stompClient = createStompClient();
        String wsUrl = "ws://localhost:" + port + "/ws";

        // 1. Authorized proctor connects and subscribes to /topic/exams/{id}/flags
        CompletableFuture<FlagBroadcastEvent> receivedEventFuture = new CompletableFuture<>();
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + authProctorJwt);

        StompSession proctorSession = stompClient
            .connectAsync(wsUrl, new WebSocketHttpHeaders(), connectHeaders, new StompSessionHandlerAdapter() {})
            .get(5, TimeUnit.SECONDS);

        proctorSession.subscribe("/topic/exams/" + exam.getId() + "/flags", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return FlagBroadcastEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedEventFuture.complete((FlagBroadcastEvent) payload);
            }
        });

        // 2. Unauthorized proctor & candidate subscribe attempts trigger STOMP ERROR / rejection
        CompletableFuture<Boolean> unauthErrorFuture = new CompletableFuture<>();
        StompHeaders unauthHeaders = new StompHeaders();
        unauthHeaders.add("Authorization", "Bearer " + unauthProctorJwt);
        StompSession unauthSession = stompClient
            .connectAsync(wsUrl, new WebSocketHttpHeaders(), unauthHeaders, new StompSessionHandlerAdapter() {
                @Override
                public void handleException(StompSession s, StompCommand cmd, StompHeaders h, byte[] p, Throwable ex) {
                    unauthErrorFuture.complete(true);
                }

                @Override
                public void handleTransportError(StompSession s, Throwable ex) {
                    unauthErrorFuture.complete(true);
                }
            })
            .get(5, TimeUnit.SECONDS);
        CompletableFuture<FlagBroadcastEvent> unauthReceived = new CompletableFuture<>();
        unauthSession.subscribe("/topic/exams/" + exam.getId() + "/flags", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return FlagBroadcastEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                unauthReceived.complete((FlagBroadcastEvent) payload);
            }
        });
        assertThat(unauthErrorFuture.get(5, TimeUnit.SECONDS)).isTrue();

        // Candidate subscription attempt also fails
        CompletableFuture<Boolean> candidateErrorFuture = new CompletableFuture<>();
        StompHeaders candHeaders = new StompHeaders();
        candHeaders.add("Authorization", "Bearer " + candidateJwt);
        StompSession candStompSession = stompClient
            .connectAsync(wsUrl, new WebSocketHttpHeaders(), candHeaders, new StompSessionHandlerAdapter() {
                @Override
                public void handleException(StompSession s, StompCommand cmd, StompHeaders h, byte[] p, Throwable ex) {
                    candidateErrorFuture.complete(true);
                }

                @Override
                public void handleTransportError(StompSession s, Throwable ex) {
                    candidateErrorFuture.complete(true);
                }
            })
            .get(5, TimeUnit.SECONDS);
        candStompSession.subscribe("/topic/exams/" + exam.getId() + "/flags", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return FlagBroadcastEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                // Should never be invoked
            }
        });
        assertThat(candidateErrorFuture.get(5, TimeUnit.SECONDS)).isTrue();

        // Small pause to ensure authorized subscription is registered on the broker
        Thread.sleep(200);

        // 3. Candidate submits signal batch crossing threshold via REST -> broadcasts STOMP flag event
        SignalBatchRequest req = new SignalBatchRequest(
            "ws-batch-1",
            List.of(new SignalEventRequest(
                "ws-evt-1",
                SignalType.UNEXPECTED_OVERLAY,
                Instant.now(),
                Map.of("elementCategory", "fixed-overlay")
            ))
        );
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        httpHeaders.setBearerAuth(candidateJwt);

        ResponseEntity<String> response = restTemplate.postForEntity(
            "/api/sessions/" + session.getId() + "/signals",
            new HttpEntity<>(req, httpHeaders),
            String.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        FlagBroadcastEvent event = receivedEventFuture.get(5, TimeUnit.SECONDS);
        assertThat(event.examId()).isEqualTo(exam.getId());
        assertThat(event.sessionId()).isEqualTo(session.getId());
        assertThat(event.flagId()).isNotNull();
        assertThat(event.signalTypes()).containsExactly(SignalType.UNEXPECTED_OVERLAY);
        assertThat(event.score()).isEqualTo(50.0);
        assertThat(event.severity()).isEqualTo(Severity.HIGH);
        assertThat(event.status()).isEqualTo(FlagStatus.OPEN);
        assertThat(event.reviewCueOnly()).isTrue();
        assertThat(unauthReceived.isDone()).isFalse();

        proctorSession.disconnect();
        stompClient.stop();
    }

    @Test
    void shouldRejectUnauthenticatedStompConnect() {
        WebSocketStompClient stompClient = createStompClient();
        String wsUrl = "ws://localhost:" + port + "/ws";

        assertThatThrownBy(() -> stompClient
            .connectAsync(wsUrl, new WebSocketHttpHeaders(), new StompHeaders(), new StompSessionHandlerAdapter() {})
            .get(5, TimeUnit.SECONDS)
        ).isInstanceOf(Exception.class);

        stompClient.stop();
    }

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        client.setMessageConverter(converter);
        return client;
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
