package io.github.prottayray.guardian.server.model;

import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/*
 * Encoded as the Spring Security username, so Redis sessions contain no Guardian classes
 * and the version is captured by the same read that verified the password.
 */
public record SessionIdentity(long userId, long authenticationVersion) {

    private static final String SEPARATOR = ":";

    public static Optional<SessionIdentity> current() {
        return from(SecurityContextHolder.getContext().getAuthentication());
    }

    public static Optional<SessionIdentity> from(Authentication authentication) {
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        String[] parts = authentication.getName().split(SEPARATOR, 2);
        return Optional.of(new SessionIdentity(Long.parseLong(parts[0]), Long.parseLong(parts[1])));
    }

    public String toUsername() {
        return userId + SEPARATOR + authenticationVersion;
    }
}
