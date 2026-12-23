package io.github.prottayray.guardian.server.responsedto;

import java.time.Instant;

public record PasswordLinkResponse(String url, Instant expiresAt) {

    @Override
    public String toString() {
        return "PasswordLinkResponse[expiresAt=" + expiresAt + "]";
    }
}
