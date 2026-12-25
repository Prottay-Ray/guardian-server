package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

// The provider ended a sign-in: one of its sessions, or everything of a person.
public record SsoLogout(
        @Nullable String sessionId, @Nullable String subject) {

    @Override
    public String toString() {
        return "SsoLogout[hidden]";
    }
}
