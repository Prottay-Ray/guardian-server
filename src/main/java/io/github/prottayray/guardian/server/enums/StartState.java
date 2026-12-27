package io.github.prottayray.guardian.server.enums;

public enum StartState {
    // New runs use what they used before, until all connected instances have the version.
    WAITING,
    STARTED
}
