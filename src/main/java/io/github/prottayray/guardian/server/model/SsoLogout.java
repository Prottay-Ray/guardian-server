package io.github.prottayray.guardian.server.model;

// The provider ended a sign-in: one of its sessions, or everything of a person.
public record SsoLogout(boolean isOneSession, String id) {

    @Override
    public String toString() {
        return "SsoLogout[hidden]";
    }
}
