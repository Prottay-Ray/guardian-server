package io.github.prottayray.guardian.server.mcp;

import java.util.Map;

// The files are in src/main/resources/mcp.
public record ToolDefinition(String title, String description, boolean readOnly, Map<String, Object> inputSchema) {}
