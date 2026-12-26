package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

// A code can be used once. The ID is the one of the token that the program got for it, or 0 for none.
public record AgentCode(AgentConsent consent, @Nullable Long tokenId) {

    public static final long NO_TOKEN = 0;

    public boolean isUsed() {
        return tokenId != null;
    }
}
