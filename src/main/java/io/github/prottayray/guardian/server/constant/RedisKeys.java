package io.github.prottayray.guardian.server.constant;

public final class RedisKeys {

    public static final String PASSWORD_ACTION = "AUTH:PASSWORD_ACTION:";
    public static final String RATE_LIMIT = "AUTH:RATE:";
    public static final String EDITOR_SESSION = "GUARDIAN:EDITOR:";
    public static final String EDITOR_SESSIONS_OF_USER = "GUARDIAN:EDITOR_SESSIONS:";
    public static final String SDK_NONCE = "SDK:NONCE:";

    private RedisKeys() {}
}
