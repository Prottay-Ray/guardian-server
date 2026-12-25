package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class SsoIntegrationTest extends IntegrationTest {

    protected static final String CONSOLE = "https://console.test";
    protected static final String START = "/api/v1/auth/sso";

    @DynamicPropertySource
    static void useProvider(DynamicPropertyRegistry properties) {
        properties.add("guardian.sso.enabled", () -> true);
        properties.add("guardian.sso.issuer", IdentityProvider::issuer);
        properties.add("guardian.sso.client-id", () -> IdentityProvider.CLIENT_ID);
        properties.add("guardian.sso.client-secret", () -> IdentityProvider.CLIENT_SECRET);
        properties.add("guardian.sso.name", () -> "Keycloak");
    }

    protected ApiClient signInWithSso(String email) {
        ApiClient client = anonymous();
        assertThat(goThrough(client, new IdentityProvider.Browser(), email, "")).isEqualTo(CONSOLE + "/");
        client.get("/api/v1/auth/csrf");
        return client;
    }

    // Returns where the browser ends up.
    protected String goThrough(ApiClient client, IdentityProvider.Browser browser, String email, String query) {
        return comeBack(client, browser.signIn(location(client.get(START + query)), email));
    }

    // The console passes this on to the server.
    protected static String comeBack(ApiClient client, URI back) {
        assertThat(back.toString()).startsWith(CONSOLE + "/api/v1/auth/sso/callback?");
        return location(client.get(back.getRawPath() + "?" + back.getRawQuery()));
    }

    protected static String location(ApiClient.Response response) {
        assertThat(response.status()).isEqualTo(302);
        return response.headers().firstValue("Location").orElseThrow();
    }

    protected static String refused(String problem) {
        return CONSOLE + "/sign-in?error=" + problem + "&to=%2F";
    }

    protected void createEmergencyAccount() {
        createUser("emergency@guardian.test", "ADMIN");
        jdbc.sql("update app_user set emergency = true where email = 'emergency@guardian.test'")
                .update();
    }
}
