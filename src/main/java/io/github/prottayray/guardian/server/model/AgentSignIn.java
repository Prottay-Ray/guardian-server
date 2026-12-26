package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

// What a program asked for, until the person answers.
public record AgentSignIn(
        AgentClient client,
        String clientId,
        String redirectUri,
        @Nullable String state,
        String codeChallenge,
        boolean readOnly) {}
