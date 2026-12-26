package io.github.prottayray.guardian.server.constant;

// What a program can ask for. The person who agrees decides, and can allow less.
public final class AgentScopes {

    public static final String READ = "guardian:read";
    public static final String WRITE = "guardian:write";
    public static final String ALL = READ + " " + WRITE;

    private AgentScopes() {}
}
