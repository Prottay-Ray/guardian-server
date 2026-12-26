package io.github.prottayray.guardian.server.support;

import io.github.prottayray.guardian.server.model.SignedRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class SdkClient {

    private static final String FLOWS = "/sdk/v1/flows";
    private static final String STATE = "/sdk/v1/instance-state";
    private static final String VERSIONS = "/sdk/v1/flow-versions";

    private final ApiClient http;
    private final String serviceName;
    private final String credentialId;
    private final byte[] secret;
    private final String audienceId;
    private String instanceId = "instance-1";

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

    public SdkClient as(String newInstanceId) {
        instanceId = newInstanceId;
        return this;
    }

    // The snapshot is the one that this instance uses.
    public ApiClient.Response pullKnowing(String snapshotId) {
        return pull(null, Map.of("If-None-Match", '"' + snapshotId + '"', "User-Agent", "guardian-java-sdk/1.4.0"));
    }

    public ApiClient.Response pull(String query) {
        return pull(query, Map.of());
    }

    public ApiClient.Response pull(String query, Map<String, String> extraHeaders) {
        Map<String, String> headers = sign("GET", query, "", System.currentTimeMillis(), newNonce());
        headers.putAll(extraHeaders);
        return http.get(withQuery(FLOWS, query), headers);
    }

    public ApiClient.Response load(Object... versionIds) {
        return load(Map.of(), versionIds);
    }

    public ApiClient.Response load(Map<String, String> extraHeaders, Object... versionIds) {
        String query = "ids=" + Stream.of(versionIds).map(Object::toString).collect(Collectors.joining(","));
        String target = withQuery(VERSIONS, query);
        Map<String, String> headers = signTarget("GET", target, "", System.currentTimeMillis(), newNonce());
        headers.putAll(extraHeaders);
        return http.get(target, headers);
    }

    public ApiClient.Response report(String body) {
        Map<String, String> headers = signTarget("POST", STATE, body, System.currentTimeMillis(), newNonce());
        return http.send("POST", STATE, body, "application/json", headers);
    }

    public ApiClient.Response send(String method, String query, String body, Map<String, String> headers) {
        return http.send(method, withQuery(FLOWS, query), body, null, headers);
    }

    public Map<String, String> sign(String method, String query, String body, long timestamp, String nonce) {
        return signTarget(method, withQuery(FLOWS, query), body, timestamp, nonce);
    }

    private Map<String, String> signTarget(String method, String target, String body, long timestamp, String nonce) {
        String[] pathAndQuery = target.split("\\?", 2);
        SignedRequest request = new SignedRequest(
                method,
                pathAndQuery[0],
                pathAndQuery.length > 1 ? pathAndQuery[1] : null,
                body.getBytes(StandardCharsets.UTF_8),
                serviceName,
                credentialId,
                Long.toString(timestamp),
                nonce,
                instanceId,
                audienceId);
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Service-Name", serviceName);
        headers.put("X-Credential-ID", credentialId);
        headers.put("X-Timestamp", Long.toString(timestamp));
        headers.put("X-Nonce", nonce);
        headers.put("X-Instance-Identifier", instanceId);
        if (audienceId != null) {
            headers.put("X-Audience-ID", audienceId);
        }
        headers.put("X-Signature", request.sign(secret));
        return headers;
    }

    public static String newNonce() {
        return UUID.randomUUID().toString();
    }

    private static String withQuery(String path, String query) {
        return path + (query == null ? "" : "?" + query);
    }
}
