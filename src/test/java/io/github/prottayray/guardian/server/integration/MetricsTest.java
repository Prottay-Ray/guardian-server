package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.service.WaitingVersionService;
import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.TestSocketUtils;

@TestPropertySource(properties = "management.prometheus.metrics.export.enabled=true")
class MetricsTest extends FlowIntegrationTest {

    private static final int METRICS_PORT = TestSocketUtils.findAvailableTcpPort();

    @Autowired
    private WaitingVersionService waiting;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void openPort(DynamicPropertyRegistry registry) {
        registry.add("guardian.metrics.port", () -> METRICS_PORT);
    }

    @Test
    void whenAgentCallsTools_thenTheyAreCounted() throws Exception {
        double calls = value("guardian_agent_calls_total", "result=\"succeeded\"");
        double refused = value("guardian_agent_calls_total", "result=\"refused\"");
        AgentClient agent = agentOf(admin, Map.of());
        agent.call("find_flows", Map.of());
        agent.call("explain_flow", Map.of("flowId", 999));

        assertThat(value("guardian_agent_calls_total", "result=\"succeeded\"")).isEqualTo(calls + 1);
        assertThat(value("guardian_agent_calls_total", "result=\"refused\"")).isEqualTo(refused + 1);
    }

    @Test
    void whenThingsHappen_thenTheyAreCounted() throws Exception {
        double signedIn = value("guardian_sign_ins_total", "result=\"succeeded\"");
        double failed = value("guardian_sign_ins_total", "result=\"failed\"");
        double rejected = value("guardian_sign_ins_total", "result=\"rejected\"");
        double badSignatures = value("guardian_sdk_rejections_total", "reason=\"signature\"");
        String credentials = "/api/v1/services/" + serviceId + "/credentials";
        SdkClient sdk = new SdkClient(anonymous(), admin.post(credentials, IN_DEVELOPMENT));

        createUser("asha@guardian.test", "MEMBER");
        signIn("asha@guardian.test");
        for (int attempt = 0; attempt < 11; attempt++) {
            anonymous().login("nobody@guardian.test", "wrong-password");
        }
        Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());
        headers.put("X-Signature", "wrong");
        sdk.send("GET", null, null, headers);
        sdk.pull(null);

        assertThat(value("guardian_sign_ins_total", "result=\"succeeded\"")).isEqualTo(signedIn + 1);
        assertThat(value("guardian_sign_ins_total", "result=\"failed\"")).isEqualTo(failed + 10);
        assertThat(value("guardian_sign_ins_total", "result=\"rejected\"")).isEqualTo(rejected + 1);
        assertThat(value("guardian_sdk_rejections_total", "reason=\"signature\""))
                .isEqualTo(badSignatures + 1);
        assertThat(value("http_server_requests_seconds_count", "status=\"200\",uri=\"/sdk/v1/flows\""))
                .isPositive();
    }

    @Test
    void whenVersionWaitsTooLong_thenTheGaugeSaysSo() throws Exception {
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        sdk.pull(null);
        publish(finalizeNewFlow("Booking", BookingFlow.graph(serviceId)));
        waiting.startAllReady();
        assertThat(value("guardian_versions_waiting", "late=\"false\"")).isEqualTo(1);

        jdbc.sql("update flow_setting set waiting_since = now() - interval '6 minutes'")
                .update();
        waiting.startAllReady();

        assertThat(value("guardian_versions_waiting", "late=\"false\"")).isZero();
        assertThat(value("guardian_versions_waiting", "late=\"true\"")).isEqualTo(1);
    }

    @Test
    void whenNothingHappenedYet_thenMetricIsThereWithZero() throws Exception {
        assertThat(scrape("GET", "/metrics").body())
                .contains(
                        "guardian_emails_total{result=\"failed\"}",
                        "guardian_sdk_without_redis_total 0.0",
                        "hikaricp_connections_active",
                        "lettuce_seconds_count",
                        "jvm_memory_used_bytes");
    }

    // Each value of a label costs memory, so nothing that a caller chooses may become one.
    @Test
    void whenCallersSendAnything_thenItDoesNotBecomeLabel() throws Exception {
        ApiClient caller = anonymous();
        caller.get("/unknown-path-1");
        caller.get("/api/v1/unknown-path-2");
        admin.get("/unknown-path-3");
        admin.get("/api/v1/flows/123456789");
        admin.send("UNKNOWNMETHOD", "/api/v1/flows", null, null, Map.of());
        caller.login("unknown-person@guardian.test", "wrong-password");
        caller.get(
                "/sdk/v1/flows", Map.of("X-Service-Name", "unknown-service", "X-Instance-Identifier", "unknown-pod"));

        String metrics = scrape("GET", "/metrics").body();

        assertThat(metrics)
                .doesNotContain("unknown-", "123456789", "UNKNOWNMETHOD", "guardian.test", "spring_security");
    }

    @Test
    void whenPortsAreMixedUp_thenNothingIsServed() throws Exception {
        for (String path : List.of("/", "/metrics/", "/actuator/health", "/api/v1/auth/csrf")) {
            assertThat(scrape("GET", path).statusCode()).as(path).isEqualTo(404);
        }
        assertThat(scrape("POST", "/metrics").statusCode()).isEqualTo(405);
        for (String path : List.of("/metrics", "/actuator/prometheus", "/actuator/metrics")) {
            assertThat(anonymous().get(path).status()).as(path).isEqualTo(401);
            assertThat(admin.get(path).status()).as(path).isEqualTo(404);
        }
    }

    private double value(String name, String labels) throws Exception {
        Matcher line = Pattern.compile("(?m)^" + name + "\\{[^}]*" + Pattern.quote(labels) + "[^}]*} (\\S+)$")
                .matcher(scrape("GET", "/metrics").body());
        assertThat(line.find()).as(name + " " + labels).isTrue();
        return Double.parseDouble(line.group(1));
    }

    private HttpResponse<String> scrape(String method, String path) throws IOException, InterruptedException {
        URI uri = URI.create("http://127.0.0.1:" + METRICS_PORT + path);
        return http.send(
                HttpRequest.newBuilder(uri)
                        .method(method, HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
