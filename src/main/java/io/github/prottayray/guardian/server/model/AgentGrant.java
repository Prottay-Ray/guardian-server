package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

// A row of agent_token that a program can renew or end.
public record AgentGrant(
        long tokenId, String clientIdHash, @Nullable String refreshHash, boolean readOnly, Instant expiresAt) {}
