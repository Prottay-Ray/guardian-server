package io.github.prottayray.guardian.server.constant;

public final class RedisKeys {

    public static final String PASSWORD_LINKS = "AUTH:PASSWORD_LINKS:";
    public static final String SSO_LOGOUTS = "AUTH:SSO_LOGOUTS:";
    public static final String AGENT_REQUESTS = "AUTH:AGENT_REQUESTS:";
    public static final String AGENT_CODES = "AUTH:AGENT_CONSENTS:";
    public static final String RATE_LIMIT = "AUTH:RATE:";
    // Not GUARDIAN:EDITOR:, where an edit can still have the old name of contextKeys, and would then keep every value.
    public static final String EDITOR_SESSION = "GUARDIAN:EDIT:";
    public static final String EDITOR_SESSIONS_OF_USER = "GUARDIAN:EDITOR_SESSIONS:";
    // Below SDK:, because the user of Redis has rights for these prefixes only.
    public static final String PROBE = "SDK:PROBE";
    public static final String SDK_NONCE = "SDK:NONCE:";
    public static final String SDK_INSTANCES = "SDK:INSTANCES:";
    public static final String SDK_SNAPSHOT = "SDK:SETTINGS:";
    public static final String SDK_LISTENING_SINCE = "SDK:LISTENING_SINCE";

    public static final String SDK_INSTANCE_STATE = "SDK:INSTANCE_REPORT:";
    public static final String SDK_LAST_REQUEST = "SDK:LAST_REQUEST:";

    private RedisKeys() {}
}
