package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

// Nothing answers at this address. The server started nevertheless.
@TestPropertySource(
        properties = {
            "guardian.sso.enabled=true",
            "guardian.sso.issuer=http://127.0.0.1:1/realms/guardian",
            "guardian.sso.client-id=guardian",
            "guardian.sso.client-secret=test-only",
            "guardian.auth.sso-attempts-per-ip=2"
        })
class SsoUnavailableTest extends IntegrationTest {

    @Test
    void whenProviderIsDown_thenEmergencyAccountCanSignIn() {
        createUser("emergency@guardian.test", "ADMIN");
        jdbc.sql("update app_user set emergency = true").update();

        assertThat(start()).isEqualTo("https://console.test/sign-in?error=PROVIDER_FAILED&to=%2Fflows");
        assertThat(signIn("emergency@guardian.test").get("/api/v1/auth/me").status())
                .isEqualTo(200);
    }

    @Test
    void whenSomebodyTriesTooOften_thenProviderIsNotAsked() {
        start();
        start();

        assertThat(start()).startsWith("https://console.test/sign-in?error=RATE_LIMITED");
    }

    private String start() {
        ApiClient.Response response = anonymous().get("/api/v1/auth/sso?returnTo=/flows");
        assertThat(response.status()).isEqualTo(302);
        return response.headers().firstValue("Location").orElseThrow();
    }
}
