package com.pdfchat.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Utility methods for retrieving the verified security context and authenticated principal.
 */
public final class SecurityUtils {

    private SecurityUtils() {
        // Private constructor for utility class
    }

    /**
     * Retrieves the authenticated UserPrincipal from the current SecurityContext.
     *
     * @return UserPrincipal
     * @throws SecurityException if no authenticated user is present
     */
    public static UserPrincipal getAuthenticatedPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new SecurityException("No authenticated security context found");
        }

        Object principal = auth.getPrincipal();
        if (principal instanceof UserPrincipal) {
            return (UserPrincipal) principal;
        }

        throw new SecurityException("Authenticated principal is not of type UserPrincipal");
    }

    /**
     * Retrieves the user ID of the currently authenticated principal.
     *
     * @return Long user ID
     * @throws SecurityException if unauthenticated
     */
    public static Long getAuthenticatedUserId() {
        return getAuthenticatedPrincipal().getId();
    }

    /**
     * Checks if a verified, non-anonymous authenticated user exists in the current SecurityContext.
     */
    public static boolean isAuthenticated() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && (auth.getPrincipal() instanceof UserPrincipal);
    }
}
