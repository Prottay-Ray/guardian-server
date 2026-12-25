package io.github.prottayray.guardian.server.mcp;

// JSON for the agent, and whether the call failed.
public record ToolAnswer(String text, boolean failed) {}
