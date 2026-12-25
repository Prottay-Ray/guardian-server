package io.github.prottayray.guardian.server.enums;

public enum MasterKeyStatus {
    ACTIVE,
    OLD,
    // Somebody said that nobody has it any more.
    LOST,
    // Another instance used it, and this one does not have it.
    MISSING
}
