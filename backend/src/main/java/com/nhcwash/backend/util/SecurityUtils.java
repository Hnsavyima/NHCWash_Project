package com.nhcwash.backend.util;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Small helpers to read the currently authenticated principal outside of a controller. */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /**
     * Email of the authenticated user, or {@code null} when the call has no user context
     * (anonymous, or a Stripe webhook triggered without JWT).
     */
    public static String currentUserEmailOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        String name = auth.getName();
        return (name == null || name.isBlank()) ? null : name;
    }
}
