package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "guardian.network.trusted-proxies=127.0.0.1",
            "guardian.network.console-networks=127.0.0.1, 203.0.113.0/24, 2001:db8::/32"
        })
@ExtendWith(OutputCaptureExtension.class)
class ConsoleNetworkTest extends IntegrationTest {

    private static final Map<String, String> OUTSIDE = from("198.51.100.1");

    @ParameterizedTest
    @ValueSource(strings = {"203.0.113.9", "2001:db8:7::1", "::ffff:203.0.113.9"})
    void whenNetworkIsAllowed_thenConsoleCanBeUsed(String address) {
        assertThat(signedInAs("ADMIN").get("/api/v1/auth/me", from(address)).status())
                .isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"198.51.100.1", "2001:db9::1", "203.0.113.9, 198.51.100.1"})
    void whenNetworkIsNotAllowed_thenSessionDoesNotHelp(String address) {
        ApiClient admin = signedInAs("ADMIN");

        for (String path : List.of("/api/v1/auth/me", "/api/v1/auth/options", "/api/v1/unknown", "/v3/api-docs")) {
            ApiClient.Response response = admin.get(path, from(address));
            assertThat(response.status()).as(path).isEqualTo(403);
            assertThat(response.code()).as(path).isEqualTo("NETWORK_NOT_ALLOWED");
        }
        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenSignInComesFromOutside_thenItIsNotEvenCounted(CapturedOutput output) {
        createUser("asha@guardian.test", "MEMBER");
        ApiClient.Response response = anonymous()
                .send(
                        "POST",
                        "/api/v1/auth/login",
                        "email=asha@guardian.test&password=" + PASSWORD,
                        "application/x-www-form-urlencoded",
                        OUTSIDE);

        assertThat(response.code()).isEqualTo("NETWORK_NOT_ALLOWED");
        assertThat(redis.keys("AUTH:RATE:*")).isEmpty();
        assertThat(output).contains("Rejected request from 198.51.100.1");
    }

    @Test
    void whenAgentComesFromOutside_thenItsTokenIsNotEvenChecked() {
        assertThat(anonymous().get("/mcp", OUTSIDE).code()).isEqualTo("NETWORK_NOT_ALLOWED");
        assertThat(anonymous().get("/mcp", from("203.0.113.9")).code()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void whenProgramComesFromOutside_thenItCannotAskToConnect() {
        for (String path : List.of(
                "/.well-known/oauth-protected-resource",
                "/.well-known/oauth-authorization-server",
                "/mcp/oauth/authorize")) {
            assertThat(anonymous().get(path, OUTSIDE).code()).as(path).isEqualTo("NETWORK_NOT_ALLOWED");
            assertThat(anonymous().get(path, from("203.0.113.9")).code())
                    .as(path)
                    .isEmpty();
        }
        for (String path : List.of("/register", "/token", "/revoke")) {
            assertThat(anonymous()
                            .send("POST", "/mcp/oauth" + path, "{}", "application/json", OUTSIDE)
                            .code())
                    .as(path)
                    .isEqualTo("NETWORK_NOT_ALLOWED");
        }
    }

    @Test
    void whenProbeComesFromOutside_thenItIsAnswered() {
        for (String probe : List.of("", "/liveness", "/readiness")) {
            assertThat(anonymous().get("/actuator/health" + probe, OUTSIDE).status())
                    .isEqualTo(200);
        }
    }

    @Test
    void whenServiceComesFromOutside_thenConsoleNetworksDoNotMatter() {
        ApiClient admin = signedInAs("ADMIN");
        long serviceId = admin.post("/api/v1/services", Map.of("name", "booking"))
                .json()
                .path("id")
                .asLong();
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));

        assertThat(sdk.pull(null, OUTSIDE).status()).isEqualTo(200);
    }

    private static Map<String, String> from(String address) {
        return Map.of("X-Forwarded-For", address);
    }
}
