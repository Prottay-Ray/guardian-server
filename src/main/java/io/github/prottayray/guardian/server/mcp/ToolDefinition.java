package io.github.prottayray.guardian.server.mcp;

import java.util.Map;

// What an agent reads about a tool. The files are in src/main/resources/mcp.
public record ToolDefinition(String title, String description, boolean readOnly, Map<String, Object> inputSchema) {}
