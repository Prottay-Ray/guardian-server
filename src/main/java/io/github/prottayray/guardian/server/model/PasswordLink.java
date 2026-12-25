package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.PasswordAction;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

// Only a link that is emailed has a code.
public record PasswordLink(
        PasswordAction action,
        String token,
        String url,
        @Nullable String code,
        Duration validity,
        Instant expiresAt) {

    @Override
    public String toString() {
        return "PasswordLink[action=" + action + ", expiresAt=" + expiresAt + "]";
    }
}
