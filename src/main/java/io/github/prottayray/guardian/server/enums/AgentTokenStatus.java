package io.github.prottayray.guardian.server.enums;

public enum AgentTokenStatus {
    ACTIVE,
    EXPIRED,
    REVOKED,
    // The password, role or status of the account changed, which also ends its sessions.
    ACCOUNT_CHANGED
}
