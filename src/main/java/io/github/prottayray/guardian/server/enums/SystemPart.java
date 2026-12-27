package io.github.prottayray.guardian.server.enums;

// Which part of Guardian did something by itself.
public enum SystemPart {
    // The variables of the deployment, which are read when the server starts.
    SERVER_START,
    // What the identity provider says about somebody who signs in.
    IDENTITY_PROVIDER,
    // The sign-in of coding agents, which ends a token when somebody uses a stolen part of it.
    AGENT_SIGN_IN,
    // Starts a version when all connected instances have it.
    VERSION_START,
    SCHEDULE
}
