package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import io.github.prottayray.guardian.server.model.AgentClientMetadata;
import io.github.prottayray.guardian.server.service.AgentClientDocumentService;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

// The deployment trusts claude.ai to describe programs. AgentClientDocumentServiceTest reads real descriptions.
@TestPropertySource(
        properties = {"guardian.mcp.client-hosts=claude.ai, agents.test", "guardian.auth.agent-sign-ins-per-ip=12"})
class AgentClientHostTest extends FlowIntegrationTest {

    private static final String CLIENT = "https://claude.ai/oauth/client";
    private static final String CALLBACK = "https://claude.ai/api/callback";

    @MockitoBean
    private AgentClientDocumentService documents;

    private AgentProgram program;

    @BeforeEach
    void describe() {
        program = new AgentProgram(anonymous());
        when(documents.read(URI.create(CLIENT))).thenReturn(description(CLIENT, "none"));
    }

    @Test
    void whenListedHostDescribesProgram_thenPersonSeesTheHostAndCodeGoesThere() {
        Map<String, String> client = Map.of("client_id", CLIENT, "redirect_uri", CALLBACK);
        String request = program.askForRequest(client);
        JsonNode shown = admin.get(AgentProgram.CONNECTIONS + request).json();
        assertThat(shown.path("clientHost").asString()).isEqualTo("claude.ai");
        assertThat(shown.path("returnsTo").asString()).isEqualTo("claude.ai");
        assertThat(shown.path("returnsToOwnComputer").asBoolean()).isFalse();

        // The host does not have to answer again.
        when(documents.read(any())).thenThrow(new AgentSignInException(AgentSignInProblem.CLIENT_UNREADABLE));
        JsonNode tokens = program.exchange(AgentProgram.approve(admin, request, Map.of()), client)
                .json();
        ApiClient.Response next = program.refresh(tokens, Map.of("client_id", CLIENT));

        assertThat(next.status()).as(next.text()).isEqualTo(200);
        assertThat(anonymous()
                        .get("/.well-known/oauth-authorization-server/mcp")
                        .json()
                        .path("client_id_metadata_document_supported")
                        .asBoolean())
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://evil.test/client",
                "https://claude.ai.evil.test/client",
                "https://claude.ai@evil.test/client",
                "https://claude.ai:8443/client",
                "https://claude.ai/",
                "https://claude.ai/a/../client",
                "https://claude.ai/client#x",
                "https://169.254.169.254/latest",
                "https://localhost/client",
                "https:claude.ai"
            })
    void whenAddressIsNotOfListedHost_thenServerCallsNobody(String clientId) {
        assertThat(program.ask(Map.of("client_id", clientId))).contains("?error=CLIENT_");

        verify(documents, never()).read(any());
    }

    @Test
    void whenDescriptionBelongsToSomebodyElseOrNeedsSecret_thenProgramIsRefused() {
        for (AgentClientMetadata wrong : List.of(
                description("https://claude.ai/other", "none"),
                description(null, "none"),
                description(CLIENT, "private_key_jwt"))) {
            when(documents.read(URI.create(CLIENT))).thenReturn(wrong);

            assertThat(program.ask(Map.of("client_id", CLIENT, "redirect_uri", CALLBACK)))
                    .endsWith("?error=CLIENT_UNREADABLE");
        }
    }

    // A program that only describes itself can say that it returns to a listed host, but it is not vouched for.
    @Test
    void whenProgramRegistersItself_thenListedHostsAreAllowedAsAddressesButNotVerified() {
        ApiClient.Response registered =
                AgentProgram.register(anonymous(), Map.of("redirect_uris", List.of(CALLBACK, "https://evil.test/")));
        assertThat(registered.json().path("redirect_uris").toString()).isEqualTo("[\"" + CALLBACK + "\"]");

        String request = program.askForRequest(
                Map.of("client_id", registered.json().path("client_id").asString(), "redirect_uri", CALLBACK));

        JsonNode shown = admin.get(AgentProgram.CONNECTIONS + request).json();
        assertThat(shown.path("clientHost").isNull()).isTrue();
        assertThat(shown.path("clientName").isNull()).isTrue();
    }

    @Test
    void whenAddressSendsTooManyRequests_thenItWaitsWhileOthersWork() {
        for (int attempt = 0; attempt < 12; attempt++) {
            program.revoke("unknown");
        }

        ApiClient.Response refused = program.revoke("unknown");

        assertThat(refused.status()).isEqualTo(429);
        assertThat(refused.code()).isEqualTo("RATE_LIMITED");
        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(200);
        assertThat(anonymous().get("/.well-known/oauth-authorization-server").status())
                .isEqualTo(200);
    }

    private static AgentClientMetadata description(String clientId, String authentication) {
        return new AgentClientMetadata(clientId, "Claude", List.of(CALLBACK), authentication, null, null);
    }
}
