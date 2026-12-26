package io.github.prottayray.guardian.server.enums;

import lombok.Getter;

@Getter
public enum RateLimitedAction {
    LOGIN("login"),
    REAUTHENTICATE("reauthenticate"),
    CHANGE_PASSWORD("change-password"),
    SET_PASSWORD("set-password"),
    FORGOT_PASSWORD("forgot-password"),
    RECORD_FAILED_LOGIN("record-failed-login"),
    AGENT_REQUEST("agent-request"),
    AGENT_SIGN_IN("agent-sign-in"),
    TRY_FLOW("try-flow"),
    SSO("sso");

    private final String key;

    RateLimitedAction(String key) {
        this.key = key;
    }
}
