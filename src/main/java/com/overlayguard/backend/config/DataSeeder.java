package com.overlayguard.backend.config;

import com.overlayguard.backend.entity.User;
import com.overlayguard.backend.entity.enums.Role;
import com.overlayguard.backend.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds controlled demonstration accounts when app.seed.enabled=true (e.g., dev profile).
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedUser("admin", "admin@overlayguard.local", "System Administrator", Role.ADMIN, "AdminPass123!");
        seedUser("proctor1", "proctor1@overlayguard.local", "Lead Proctor", Role.PROCTOR, "ProctorPass123!");
        seedUser("candidate1", "candidate1@overlayguard.local", "Demo Candidate", Role.CANDIDATE, "CandidatePass123!");
    }

    private void seedUser(String username, String email, String fullName, Role role, String rawPassword) {
        if (userRepository.existsByUsername(username)) {
            return;
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setFullName(fullName);
        user.setRole(role);
        user.setActive(true);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        userRepository.save(user);
    }
}
