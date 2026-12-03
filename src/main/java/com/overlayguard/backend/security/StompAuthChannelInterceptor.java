package com.overlayguard.backend.security;

import com.overlayguard.backend.exception.ForbiddenOperationException;
import com.overlayguard.backend.repository.ExamRepository;
import com.overlayguard.backend.service.ExamAuthorizationService;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/**
 * Enforces JWT authentication on STOMP CONNECT and exam-level authorization on SUBSCRIBE.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompAuthChannelInterceptor.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern EXAM_FLAGS_TOPIC_PATTERN =
        Pattern.compile("^/topic/exams/([0-9a-fA-F\\-]{36})/flags$");

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final ExamRepository examRepository;
    private final ExamAuthorizationService examAuthorizationService;

    public StompAuthChannelInterceptor(
        JwtService jwtService,
        CustomUserDetailsService userDetailsService,
        ExamRepository examRepository,
        ExamAuthorizationService examAuthorizationService
    ) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.examRepository = examRepository;
        this.examAuthorizationService = examAuthorizationService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticateConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            authorizeSubscription(accessor);
        } else if (StompCommand.SEND.equals(command)) {
            String destination = accessor.getDestination();
            if (destination != null && destination.startsWith("/topic/")) {
                throw new AccessDeniedException("Clients are not permitted to publish to broadcast topics");
            }
        }
        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null) {
            authHeader = accessor.getFirstNativeHeader("authorization");
        }
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            log.warn("Rejected STOMP CONNECT without Bearer token");
            throw new AccessDeniedException("Authentication token is required for WebSocket connection");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        Optional<JwtService.JwtPrincipal> principalOpt = jwtService.parseAndValidate(token);
        if (principalOpt.isEmpty()) {
            log.warn("Rejected STOMP CONNECT with invalid or expired JWT");
            throw new AccessDeniedException("Invalid or expired JWT token");
        }

        UserDetails userDetails = userDetailsService.loadUserByUsername(principalOpt.get().username());
        if (!userDetails.isEnabled()) {
            log.warn("Rejected STOMP CONNECT for disabled user {}", principalOpt.get().username());
            throw new AccessDeniedException("User account is disabled");
        }

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
            userDetails,
            null,
            userDetails.getAuthorities()
        );
        accessor.setUser(authentication);
        log.debug("Authenticated STOMP CONNECT for user {}", userDetails.getUsername());
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof Authentication auth)
            || !(auth.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new AccessDeniedException("Unauthenticated STOMP subscription attempt");
        }

        String destination = accessor.getDestination();
        if (destination == null) {
            throw new AccessDeniedException("Subscription destination is required");
        }

        Matcher matcher = EXAM_FLAGS_TOPIC_PATTERN.matcher(destination);
        if (!matcher.matches()) {
            log.warn("Rejected unauthorized STOMP SUBSCRIBE destination={} for user={}",
                destination, userDetails.getUsername());
            throw new AccessDeniedException("Subscription destination is not authorized: " + destination);
        }

        UUID examId = UUID.fromString(matcher.group(1));
        if (!examRepository.existsById(examId)) {
            throw new AccessDeniedException("Examination not found for subscription: " + examId);
        }

        try {
            examAuthorizationService.verifyExamMonitoringAccess(examId, userDetails);
            log.debug("Authorized STOMP SUBSCRIBE destination={} for user={}", destination, userDetails.getUsername());
        } catch (ForbiddenOperationException ex) {
            log.warn("Denied STOMP SUBSCRIBE destination={} for user={}: {}",
                destination, userDetails.getUsername(), ex.getMessage());
            throw new AccessDeniedException(ex.getMessage());
        }
    }
}
