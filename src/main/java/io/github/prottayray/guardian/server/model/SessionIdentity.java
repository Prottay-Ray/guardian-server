package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.UserRole;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/*
 * Encoded as the Spring Security username, so Redis sessions contain no Guardian classes
 * and the version is captured by the same read that verified the password.
 */
public record SessionIdentity(long userId, long authenticationVersion, boolean admin) {

    private static final String SEPARATOR = ":";
    private static final String ADMIN_AUTHORITY = "ROLE_" + UserRole.ADMIN;

    public static Optional<SessionIdentity> current() {
        return from(SecurityContextHolder.getContext().getAuthentication());
    }

    public static Optional<SessionIdentity> from(Authentication authentication) {
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        String[] parts = authentication.getName().split(SEPARATOR, 2);
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
        return Optional.of(new SessionIdentity(Long.parseLong(parts[0]), Long.parseLong(parts[1]), admin));
    }

    public String toUsername() {
        return userId + SEPARATOR + authenticationVersion;
    }
}
