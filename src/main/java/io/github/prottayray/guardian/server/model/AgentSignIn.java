package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

public record AgentSignIn(
        AgentClient client,
        String clientId,
        String redirectUri,
        @Nullable String state,
        String codeChallenge,
        boolean readOnly) {}
