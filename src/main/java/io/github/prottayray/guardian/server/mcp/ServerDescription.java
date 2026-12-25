package io.github.prottayray.guardian.server.mcp;

// What an agent learns about this server when it connects.
public record ServerDescription(String name, String version, String instructions) {}
