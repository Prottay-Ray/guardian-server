package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"guardian.mcp.enabled=false", "guardian.mcp.url=https://agents.test/mcp"})
class AgentsDisabledTest extends IntegrationTest {

    @Test
    void whenDeploymentDoesNotAllowAgents_thenThereAreNoTokensAndNoServer() {
        ApiClient admin = signedInAs("ADMIN");

        ApiClient.Response options = admin.get("/api/v1/agent-tokens/options");
        assertThat(options.json().path("enabled").asBoolean()).isFalse();
        assertThat(options.json().path("url").asString()).isEqualTo("https://agents.test/mcp");
        assertThat(admin.post("/api/v1/agent-tokens", Map.of("name", "x")).code())
                .isEqualTo("AGENTS_DISABLED");
        assertThat(admin.post("/mcp", Map.of()).status()).isEqualTo(404);
        assertThat(anonymous().get("/mcp").status()).isEqualTo(401);
    }
}
