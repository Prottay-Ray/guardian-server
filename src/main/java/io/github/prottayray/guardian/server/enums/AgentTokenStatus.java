package io.github.prottayray.guardian.server.enums;

public enum AgentTokenStatus {
    ACTIVE,
    EXPIRED,
    REVOKED,
    // The password, role or status of the account changed, which also ends its sessions.
    ACCOUNT_CHANGED,
    // The person did not sign in for a while. With single sign-on, that can mean they left. Works again afterwards.
    SIGN_IN_NEEDED
}
