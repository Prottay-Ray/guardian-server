package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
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
        "2001:db8::7, 2001:db8::7"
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
        ApiClient client = anonymous();
        client.send(
                "POST",
                "/api/v1/auth/login",
                "email=x@guardian.test&password=wrong",
                "application/x-www-form-urlencoded",
                Map.of("X-Forwarded-For", forwarded));
    }
}
