package io.github.prottayray.guardian.server.support;

import io.github.prottayray.guardian.server.model.SignedRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SdkClient {

    private final ApiClient http;
    private final String serviceName;
    private final String credentialId;
    private final byte[] secret;
    private final String audienceId;

    public SdkClient(ApiClient http, ApiClient.Response issuedCredential) {
        this(http, issuedCredential, null);
    }

    public SdkClient(ApiClient http, ApiClient.Response issuedCredential, String audienceId) {
        this.audienceId = audienceId;
        this.http = http;
        serviceName = issuedCredential.json().path("serviceName").asString();
        credentialId = issuedCredential.json().path("credentialId").asString();
        secret = Base64.getUrlDecoder()
                .decode(issuedCredential.json().path("secret").asString());
    }

    public ApiClient.Response pull(String query) {
        return pull(query, Map.of());
    }

    public ApiClient.Response pull(String query, Map<String, String> extraHeaders) {
        Map<String, String> headers = sign("GET", query, "", System.currentTimeMillis(), newNonce());
        headers.putAll(extraHeaders);
        return http.get(path(query), headers);
    }

    public ApiClient.Response send(String method, String query, String body, Map<String, String> headers) {
        return http.send(method, path(query), body, null, headers);
    }

    public Map<String, String> sign(String method, String query, String body, long timestamp, String nonce) {
        SignedRequest request = new SignedRequest(
                method,
                "/sdk/v1/flow-versions",
                query,
                body.getBytes(StandardCharsets.UTF_8),
                serviceName,
                credentialId,
                Long.toString(timestamp),
                nonce,
                "instance-1",
                audienceId);
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Service-Name", serviceName);
        headers.put("X-Credential-ID", credentialId);
        headers.put("X-Timestamp", Long.toString(timestamp));
        headers.put("X-Nonce", nonce);
        headers.put("X-Instance-Identifier", "instance-1");
        if (audienceId != null) {
            headers.put("X-Audience-ID", audienceId);
        }
        headers.put("X-Signature", request.sign(secret));
        return headers;
    }

    public static String newNonce() {
        return UUID.randomUUID().toString();
    }

    private static String path(String query) {
        return "/sdk/v1/flow-versions" + (query == null ? "" : "?" + query);
    }
}
