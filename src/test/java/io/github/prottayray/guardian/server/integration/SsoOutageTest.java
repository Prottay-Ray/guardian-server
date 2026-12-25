package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IdentityProvider;
import io.github.prottayray.guardian.server.support.Outage;
import io.github.prottayray.guardian.server.support.RedisServer;
import io.github.prottayray.guardian.server.support.SsoIntegrationTest;
import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.testcontainers.postgresql.PostgreSQLContainer;

@ExtendWith(OutputCaptureExtension.class)
class SsoOutageTest extends SsoIntegrationTest {

    @Autowired
    private PostgreSQLContainer postgresContainer;

    @Test
    void whenRedisDoesNotAnswer_thenNobodyIsSentToTheProvider(CapturedOutput output) {
        ApiClient visitor = anonymous();

        ApiClient.Response response = Outage.of(RedisServer.container(), () -> visitor.get(START));

        assertOutage(response, output);
        assertThat(visitor.get(START).status()).isEqualTo(302);
    }

    @Test
    void whenPostgresDoesNotAnswer_thenReturnFromProviderIsNotTheirFault(CapturedOutput output) {
        createEmergencyAccount();
        String email = "asha-" + UUID.randomUUID() + "@guardian.test";
        createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);
        ApiClient asha = anonymous();
        URI back = new IdentityProvider.Browser().signIn(location(asha.get(START)), email);

        ApiClient.Response response =
                Outage.of(postgresContainer, () -> asha.get(back.getRawPath() + "?" + back.getRawQuery()));

        assertOutage(response, output);
        signInWithSso(email);
    }

    private static void assertOutage(ApiClient.Response response, CapturedOutput output) {
        assertThat(response.status()).isEqualTo(503);
        assertThat(response.code()).isEqualTo("DEPENDENCY_UNAVAILABLE");
        assertThat(output)
                .contains("A required data store is unavailable. ")
                .doesNotContain("\tat ", "Single sign-on failed");
    }
}
