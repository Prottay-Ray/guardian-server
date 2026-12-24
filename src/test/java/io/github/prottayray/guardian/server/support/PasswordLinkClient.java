package io.github.prottayray.guardian.server.support;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

// Uses a password link the way that its recipient does. Only an emailed link has a code.
public record PasswordLinkClient(
        ApiClient client,
        long userId,
        String token,
        @Nullable String code) {

    public static final String NEW_PASSWORD = "another-long-password";

    public static PasswordLinkClient of(ApiClient client, String url, @Nullable String code) {
        String[] values = URI.create(url).getFragment().split("[=&]");
        return new PasswordLinkClient(client, Long.parseLong(values[1]), values[3], code);
    }

    public static PasswordLinkClient of(ApiClient client, JsonNode passwordLink) {
        return of(client, passwordLink.path("url").asString(), (String) null);
    }

    public ApiClient.Response setPassword() {
        return setPassword(code);
    }

    public ApiClient.Response setPassword(@Nullable String enteredCode) {
        Map<String, Object> request = new HashMap<>(Map.of("userId", userId, "token", token, "password", NEW_PASSWORD));
        if (enteredCode != null) {
            request.put("code", enteredCode);
        }
        return client.post("/api/v1/auth/set-password", request);
    }

    public boolean isUsable() {
        return check().path("usable").asBoolean();
    }

    public JsonNode check() {
        return client.post("/api/v1/auth/set-password/check", Map.of("userId", userId, "token", token))
                .json();
    }

    public String wrongCode() {
        return code.charAt(0) == '0' ? "1" + code.substring(1) : "0" + code.substring(1);
    }
}
