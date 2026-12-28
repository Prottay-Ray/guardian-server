package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

public record AgentConsent(
        AgentSignIn signIn,
        long userId,
        long authenticationVersion,
        String tokenName,
        long lifetimeMs,
        @Nullable FlowSelection selection,
        boolean readOnly,
        long expiresAtMs) {}
