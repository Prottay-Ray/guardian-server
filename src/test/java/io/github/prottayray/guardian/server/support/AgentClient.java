package io.github.prottayray.guardian.server.support;

import java.util.HashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Speaks the protocol of coding agents, as they do since July 2026 or as they did before.
public class AgentClient {

    public static final String CURRENT = "2026-07-28";
    public static final String EARLIER = "2025-11-25";

    public record Answer(boolean failed, JsonNode json, String text) {

        public JsonNode result() {
            return json.path("result");
        }

        public String code() {
            return json.path("code").asString("");
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ApiClient http;
    private final String token;
    private final String protocol;

    public AgentClient(ApiClient http, String token) {
        this(http, token, CURRENT);
    }

    public AgentClient(ApiClient http, String token, String protocol) {
        this.http = http;
        this.token = token;
        this.protocol = protocol;
    }

    public Answer call(String tool, Map<String, Object> arguments) {
        ApiClient.Response response = send("tools/call", Map.of("name", tool, "arguments", arguments), Map.of());
        JsonNode result = response.json().path("result");
        String text = result.path("content").path(0).path("text").asString("");
        if (text.isEmpty()) {
            throw new IllegalStateException(
                    response.status() + " " + response.json().toString());
        }
        JsonNode json = text.startsWith("{") ? JSON.readTree(text) : JSON.createObjectNode();
        return new Answer(result.path("isError").asBoolean(false), json, text);
    }

    public ApiClient.Response send(String method, Map<String, Object> params, Map<String, String> headers) {
        Map<String, Object> allParams = new HashMap<>(params);
        Map<String, String> allHeaders = new HashMap<>(Map.of(
                "Authorization",
                "Bearer " + token,
                "Accept",
                "application/json, text/event-stream",
                "MCP-Protocol-Version",
                protocol));
        if (CURRENT.equals(protocol)) {
            allParams.put(
                    "_meta",
                    Map.of(
                            "io.modelcontextprotocol/protocolVersion", protocol,
                            "io.modelcontextprotocol/clientInfo", Map.of("name", "test", "version", "1"),
                            "io.modelcontextprotocol/clientCapabilities", Map.of()));
            allHeaders.put("Mcp-Method", method);
            if (params.get("name") instanceof String name) {
                allHeaders.put("Mcp-Name", name);
            }
        }
        allHeaders.putAll(headers);
        String body = JSON.writeValueAsString(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", allParams));
        return http.send("POST", "/mcp", body, "application/json", allHeaders);
    }
}
