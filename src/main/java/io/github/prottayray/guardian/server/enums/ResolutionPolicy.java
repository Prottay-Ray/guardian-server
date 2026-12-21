package io.github.prottayray.guardian.server.enums;

public enum ResolutionPolicy {
    INITIALIZE,
    COOKIE_ONLY,
    IDENTIFIER_ONLY,
    COOKIE_OR_IDENTIFIER;

    public boolean usesLookup() {
        return this == IDENTIFIER_ONLY || this == COOKIE_OR_IDENTIFIER;
    }
}
