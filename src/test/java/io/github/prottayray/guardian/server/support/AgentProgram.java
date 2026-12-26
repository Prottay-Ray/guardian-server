package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.Hashing;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

// A program that lets its person sign in with the browser. The browser of the person only follows the addresses.
public class AgentProgram {

    public static final String OAUTH = "/mcp/oauth";
    public static final String CONNECTIONS = "/api/v1/agent-connections/";
    public static final String CALLBACK = "http://localhost:53211/callback";
    public static final String PAGE = "https://console.test/connect-agent";

    private static final String VERIFIER = "a-verifier-that-only-this-program-knows-0123456789";

    private final ApiClient http;
    private final String clientId;

    public AgentProgram(ApiClient http) {
        this(http, "Claude Code");
    }

    public AgentProgram(ApiClient http, String name) {
        this.http = http;
        ApiClient.Response registered =
                register(http, Map.of("client_name", name, "redirect_uris", List.of("http://localhost/callback")));
        assertThat(registered.status()).as(registered.text()).isEqualTo(201);
        this.clientId = registered.json().path("client_id").asString();
    }

    public static ApiClient.Response register(ApiClient http, Object description) {
        return http.post(OAUTH + "/register", description);
    }

    public String clientId() {
        return clientId;
    }

    // Where the browser goes. A change to null leaves the parameter out.
    public String ask(Map<String, String> changes) {
        Map<String, String> query = new HashMap<>(Map.of(
                "response_type", "code",
                "client_id", clientId,
                "redirect_uri", CALLBACK,
                "scope", "guardian:read guardian:write",
                "state", "of the program & only it",
                "resource", "https://console.test/mcp",
                "code_challenge", challenge(),
                "code_challenge_method", "S256"));
        query.putAll(changes);
        ApiClient.Response response = http.get(OAUTH + "/authorize?" + encode(query));
        assertThat(response.status()).as(response.text()).isEqualTo(302);
        return response.headers().firstValue("Location").orElseThrow();
    }

    public String askForRequest(Map<String, String> changes) {
        String address = ask(changes);
        assertThat(address).startsWith(PAGE + "?request=");
        return parameters(address).get("request");
    }

    public String getCode(ApiClient person, Map<String, Object> decision) {
        return approve(person, askForRequest(Map.of()), decision);
    }

    public static String approve(ApiClient person, String request, Map<String, Object> decision) {
        Map<String, Object> body = new HashMap<>(decision);
        body.putIfAbsent("name", "Laptop");
        ApiClient.Response approved = person.post(CONNECTIONS + request + "/approve", body);
        assertThat(approved.status()).as(approved.text()).isEqualTo(200);
        return parameters(approved.json().path("redirectTo").asString()).get("code");
    }

    public ApiClient.Response exchange(String code) {
        return exchange(code, Map.of());
    }

    public ApiClient.Response exchange(String code, Map<String, String> changes) {
        Map<String, String> form = new HashMap<>(Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "redirect_uri", CALLBACK,
                "client_id", clientId,
                "code_verifier", VERIFIER));
        form.putAll(changes);
        return post("/token", form);
    }

    public JsonNode connect(ApiClient person, Map<String, Object> decision) {
        ApiClient.Response tokens = exchange(getCode(person, decision));
        assertThat(tokens.status()).as(tokens.text()).isEqualTo(200);
        return tokens.json();
    }

    public ApiClient.Response refresh(JsonNode tokens) {
        return refresh(tokens, Map.of());
    }

    public ApiClient.Response refresh(JsonNode tokens, Map<String, String> changes) {
        Map<String, String> form = new HashMap<>(Map.of(
                "grant_type",
                "refresh_token",
                "refresh_token",
                tokens.path("refresh_token").asString(),
                "client_id",
                clientId));
        form.putAll(changes);
        return post("/token", form);
    }

    public ApiClient.Response revoke(String token) {
        return post("/revoke", Map.of("token", token, "client_id", clientId));
    }

    public AgentClient agent(JsonNode tokens) {
        return new AgentClient(http, tokens.path("access_token").asString());
    }

    public ApiClient.Response post(String path, Map<String, String> form) {
        return http.send("POST", OAUTH + path, encode(form), "application/x-www-form-urlencoded", Map.of());
    }

    public static Map<String, String> parameters(String address) {
        return Arrays.stream(address.substring(address.indexOf('?') + 1).split("&"))
                .map(part -> part.split("=", 2))
                .collect(Collectors.toMap(part -> part[0], part -> URLDecoder.decode(part[1], StandardCharsets.UTF_8)));
    }

    private static String challenge() {
        return Base64Url.encode(HexFormat.of().parseHex(Hashing.sha256Hex(VERIFIER)));
    }

    private static String encode(Map<String, String> values) {
        return values.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
