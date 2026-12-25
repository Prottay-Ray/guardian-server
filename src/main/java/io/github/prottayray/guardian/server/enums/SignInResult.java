package io.github.prottayray.guardian.server.enums;

public enum SignInResult {
    SUCCEEDED,
    FAILED,
    // Too many attempts, so the password was not even checked.
    REJECTED
}
