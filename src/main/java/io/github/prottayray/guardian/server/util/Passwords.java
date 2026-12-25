package io.github.prottayray.guardian.server.util;

import io.github.prottayray.guardian.server.constant.Limits;
import org.jspecify.annotations.Nullable;

public final class Passwords {

    private Passwords() {}

    // For a password from a variable of the deployment, which no request has checked.
    public static void requireStrong(@Nullable String password, String variable) {
        if (password == null || password.length() < Limits.MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    variable + " must have at least " + Limits.MIN_PASSWORD_LENGTH + " characters");
        }
    }
}
