package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.util.Hashing;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.context.TestPropertySource;

// The rate limit for sign-ins shows which address the server believes. The tests connect from 127.0.0.1.
@TestPropertySource(properties = "guardian.network.trusted-proxies=127.0.0.0/8, 10.9.0.0/16, 2001:db8:9::/48")
class ClientAddressTest extends IntegrationTest {

    @ParameterizedTest
    @CsvSource({
        "203.0.113.9, 203.0.113.9",
        "'198.51.100.1, 203.0.113.9', 203.0.113.9",
        "'203.0.113.9, 10.9.0.4', 203.0.113.9",
        "'203.0.113.9, 2001:db8:9::4, 10.9.0.4', 203.0.113.9",
        "'203.0.113.9, 10.8.0.4', 10.8.0.4",
        "2001:db8::7, 2001:db8::/64"
    })
    void whenProxyIsTrusted_thenTheLastOtherAddressCounts(String forwarded, String client) {
        signInFrom(forwarded);

        assertThat(redis.hasKey("AUTH:RATE:login:IP:" + client)).isTrue();
    }

    @Test
    void whenProxyUsesHttps_thenRequestCountsAsSecure() {
        ApiClient.Response response = anonymous()
                .get("/api/v1/auth/csrf", Map.of("X-Forwarded-For", "203.0.113.9", "X-Forwarded-Proto", "https"));

        assertThat(response.headers().firstValue("Strict-Transport-Security")).isPresent();
    }

    private void signInFrom(String forwarded) {
        signIn("x@guardian.test", "wrong", forwarded);
    }

    // Whoever knows an address must not be able to lock its owner out, also not with all addresses of an IPv6 network.
    @Test
    void whenOthersFailToSignIn_thenThePersonStillCan() {
        createUser("admin@guardian.test", "ADMIN");
        for (int attempt = 1; attempt <= 40; attempt++) {
            signIn("admin@guardian.test", "wrong", "2001:db8:7::" + attempt);
        }

        assertThat(signIn("admin@guardian.test", PASSWORD, "2001:db8:7::99").code())
                .isEqualTo("RATE_LIMITED");
        assertThat(signIn("admin@guardian.test", PASSWORD, "203.0.113.9").status())
                .isEqualTo(204);
    }

    @Test
    void whenManyAddressesFailToSignIn_thenAccountIsLimited() {
        createUser("admin@guardian.test", "ADMIN");
        signIn("admin@guardian.test", "wrong", "203.0.113.1");
        String key = "AUTH:RATE:login:ACCOUNT:" + Hashing.sha256Hex("admin@guardian.test");
        redis.opsForValue().set(key, "498", Duration.ofMinutes(15));

        assertThat(signIn("admin@guardian.test", "wrong", "203.0.113.2").status())
                .isEqualTo(401);
        assertThat(signIn("admin@guardian.test", PASSWORD, "203.0.113.3").status())
                .isEqualTo(204);
        // The person signed in, and the failures of the others still count.
        assertThat(redis.opsForValue().get(key)).isEqualTo("499");
        assertThat(signIn("admin@guardian.test", "wrong", "203.0.113.4").status())
                .isEqualTo(401);
        assertThat(signIn("admin@guardian.test", PASSWORD, "203.0.113.5").code())
                .isEqualTo("RATE_LIMITED");
    }

    private ApiClient.Response signIn(String email, String password, String forwarded) {
        String form = "email=%s&password=%s"
                .formatted(
                        URLEncoder.encode(email, StandardCharsets.UTF_8),
                        URLEncoder.encode(password, StandardCharsets.UTF_8));
        return anonymous()
                .send(
                        "POST",
                        "/api/v1/auth/login",
                        form,
                        "application/x-www-form-urlencoded",
                        Map.of("X-Forwarded-For", forwarded));
    }
}
