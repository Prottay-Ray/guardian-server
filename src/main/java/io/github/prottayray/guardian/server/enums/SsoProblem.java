package io.github.prottayray.guardian.server.enums;

// Why single sign-on failed. The console gets the name in the address, so names never change.
public enum SsoProblem {
    // The provider cannot be reached, answered with an error, or the sign-in took too long.
    PROVIDER_FAILED,
    // The person cancelled, or may not use Guardian according to the provider.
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
    // Somebody was to confirm who they are, and another person signed in.
    OTHER_PERSON,
    // The provider did not say that the person just signed in.
    NOT_CONFIRMED,
    RATE_LIMITED
}
