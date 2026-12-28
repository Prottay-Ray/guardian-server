package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record SsoSession(
        String subject,
        @Nullable String sessionId,
        @Nullable Instant authenticatedAt) {}
