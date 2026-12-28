package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record AgentGrant(
        long tokenId, String clientIdHash, @Nullable String refreshHash, boolean readOnly, Instant expiresAt) {}
