package io.github.prottayray.guardian.server.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record AgentConsent(
        AgentSignIn signIn,
        long userId,
        long authenticationVersion,
        String tokenName,
        long lifetimeMs,
        @Nullable FlowSelection selection,
        boolean readOnly,
        Boolean readsAuditLog,
        long expiresAtMs) {

    // The previous release does not write this field.
    public AgentConsent {
        readsAuditLog = Objects.requireNonNullElse(readsAuditLog, false);
    }
}
