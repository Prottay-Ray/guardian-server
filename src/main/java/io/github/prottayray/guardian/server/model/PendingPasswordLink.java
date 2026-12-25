package io.github.prottayray.guardian.server.model;

// What Redis keeps about a link. The hash of the code is empty when the link has none.
public record PendingPasswordLink(String codeHash, long authenticationVersion, long expiresAtMs, int wrongCodes) {

    public boolean needsCode() {
        return !codeHash.isEmpty();
    }
}
