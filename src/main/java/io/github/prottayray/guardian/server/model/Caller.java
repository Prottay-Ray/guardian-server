package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.exception.ApiException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/*
 * Who makes a request: a person with a session, or a coding agent that acts for a person. "admin" is about the person.
 * An agent never has the authority of an administrator, and its access is limited everywhere.
 *
 * A person is encoded as the Spring Security username, so Redis sessions contain no Guardian classes
 * and the version is captured by the same read that verified the password.
 */
public record Caller(
        long userId,
        long authenticationVersion,
        boolean admin,
        @Nullable AgentAccess agent) {

    private static final String SEPARATOR = ":";
    private static final String ADMIN_AUTHORITY = "ROLE_" + UserRole.ADMIN;

    public Caller(long userId, long authenticationVersion, boolean admin) {
        this(userId, authenticationVersion, admin, null);
    }

    public static Optional<Caller> current() {
        return from(SecurityContextHolder.getContext().getAuthentication());
    }

    public static Optional<Caller> from(@Nullable Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof Caller agent) {
            return Optional.of(agent);
        }
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        String[] parts = authentication.getName().split(SEPARATOR, 2);
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
        return Optional.of(new Caller(Long.parseLong(parts[0]), Long.parseLong(parts[1]), admin));
    }

    // For work that belongs to a person alone, such as their unsaved changes.
    public void requirePerson() {
        if (agent != null) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED, "A coding agent cannot do this. A person can, in the console");
        }
    }

    public @Nullable Long agentTokenId() {
        return agent == null ? null : agent.tokenId();
    }

    public AccessLevel limit(AccessLevel level) {
        return agent == null ? level : agent.limit(level);
    }

    // Whether a token leaves it to the access of the person, which has to be checked too.
    public boolean coversProject(long projectId) {
        return selection().map(chosen -> chosen.hasProject(projectId)).orElse(true);
    }

    public boolean coversFlow(long flowId, long projectId) {
        return selection().map(chosen -> chosen.covers(flowId, projectId)).orElse(true);
    }

    // Empty when nothing but the access of the person limits the projects and flows.
    public Optional<FlowSelection> selection() {
        return Optional.ofNullable(agent).map(AgentAccess::selection);
    }

    public String toUsername() {
        return userId + SEPARATOR + authenticationVersion;
    }
}
