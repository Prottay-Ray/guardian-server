package io.github.prottayray.guardian.server.enums;

public enum SystemPart {
    SERVER_START,
    IDENTITY_PROVIDER,
    // Ends a token when somebody uses a stolen part of it.
    AGENT_SIGN_IN,
    VERSION_START,
    SCHEDULE
}
