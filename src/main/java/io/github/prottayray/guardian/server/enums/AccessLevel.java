package io.github.prottayray.guardian.server.enums;

// Each level includes the ones before it.
public enum AccessLevel {
    VIEWER,
    EDITOR,
    MANAGER;

    public boolean includes(AccessLevel other) {
        return compareTo(other) >= 0;
    }
}
