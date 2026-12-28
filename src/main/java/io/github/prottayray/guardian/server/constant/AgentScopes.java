package io.github.prottayray.guardian.server.constant;

public final class AgentScopes {

    public static final String READ = "guardian:read";
    public static final String WRITE = "guardian:write";
    public static final String ALL = READ + " " + WRITE;

    private AgentScopes() {}
}
