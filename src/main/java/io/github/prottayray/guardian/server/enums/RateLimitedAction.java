package io.github.prottayray.guardian.server.enums;

import lombok.Getter;

@Getter
public enum RateLimitedAction {
    LOGIN("login"),
    REAUTHENTICATE("reauthenticate"),
    CHANGE_PASSWORD("change-password"),
    SET_PASSWORD("set-password"),
    FORGOT_PASSWORD("forgot-password");

    private final String key;

    RateLimitedAction(String key) {
        this.key = key;
    }
}
