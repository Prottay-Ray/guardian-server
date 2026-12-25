package io.github.prottayray.guardian.server.model;

import java.util.Set;
import org.jspecify.annotations.Nullable;

// What the provider says about a person.
public record SsoIdentity(
        String issuer,
        String subject,
        @Nullable String email,
        boolean emailVerified,
        @Nullable String name,
        Set<String> groups) {

    @Override
    public String toString() {
        return "SsoIdentity[hidden]";
    }
}
