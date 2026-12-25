package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.Hashing;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;

// What a coding agent sends. Only the hash is stored.
public record AgentSecret(String value) {

    // Lets scanners recognise a token that was published by mistake.
    private static final String PREFIX = "guardian_agent_";
    private static final int BYTES = 32;

    public static AgentSecret generate() {
        return new AgentSecret(PREFIX + Base64Url.encode(SecureRandomBytes.generate(BYTES)));
    }

    public String hash() {
        return Hashing.sha256Hex(value);
    }

    @Override
    public String toString() {
        return "AgentSecret[hidden]";
    }
}
