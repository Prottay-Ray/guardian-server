package io.github.prottayray.guardian.server.enums;

// The console gets the name in the address, so names never change.
public enum SsoProblem {
    PROVIDER_FAILED,
    PROVIDER_REFUSED,
    EMAIL_NOT_VERIFIED,
    ACCOUNT_UNKNOWN,
    ACCOUNT_INACTIVE,
    // Somebody else at the provider had this email address before.
    ACCOUNT_IN_USE,
    // The address belongs to an emergency account, which only has a password.
    EMERGENCY_ACCOUNT,
    // This administrator would lose the password, and nobody else could sign in when the provider is down.
    EMERGENCY_ACCOUNT_NEEDED,
    OTHER_PERSON,
    NOT_CONFIRMED,
    RATE_LIMITED
}
