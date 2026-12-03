package com.overlayguard.backend.security;

import com.overlayguard.backend.entity.enums.Role;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Convenience accessor for the currently authenticated user principal.
 */
@Component
public class SecurityUtils {

    public CustomUserDetails getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new IllegalStateException("No authenticated CustomUserDetails principal in context");
        }
        return userDetails;
    }

    public UUID getCurrentUserId() {
        return getCurrentUser().getId();
    }

    public Role getCurrentRole() {
        return getCurrentUser().getRole();
    }
}
