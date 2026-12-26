package io.github.prottayray.guardian.server.model;

import java.util.Set;
import org.jspecify.annotations.Nullable;

// What a person agreed to. The program gets its token with the code that belongs to it.
public record AgentConsent(
        AgentSignIn signIn,
        long userId,
        long authenticationVersion,
        String tokenName,
        long lifetimeMs,
        @Nullable Set<Long> projectIds,
        boolean readOnly,
        long expiresAtMs) {}
