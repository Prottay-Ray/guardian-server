package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

// The session at the provider that a sign-in belongs to, and when the person last proved who they are.
public record SsoSession(
        String subject,
        @Nullable String sessionId,
        @Nullable Instant authenticatedAt) {}
