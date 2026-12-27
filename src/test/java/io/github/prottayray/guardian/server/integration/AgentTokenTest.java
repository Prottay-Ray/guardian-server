package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class AgentTokenTest extends FlowIntegrationTest {

    private static final String TOKENS = "/api/v1/agent-tokens";

    @Test
    void whenTokenIsCreated_thenItIsShownOnceAndOnlyItsHashIsStored() {
        JsonNode issued = createToken(admin, Map.of("name", "Claude Code"));
        String secret = issued.path("secret").asString();

        assertThat(secret).startsWith("guardian_agent_").hasSizeGreaterThan(55);
        assertThat(admin.get(TOKENS).json().toString()).contains("Claude Code").doesNotContain(secret);
        assertThat(jdbc.sql("select row_to_json(t)::text from agent_token t")
                        .query(String.class)
                        .single())
                .doesNotContain(secret);
        assertThat(jdbc.sql("select extract(epoch from expires_at - created_at)::bigint / 86400 from agent_token")
                        .query(Long.class)
                        .single())
                .isEqualTo(30);
    }

    @Test
    void whenTokenIsUsed_thenListSaysWhenAndFromWhere() {
        AgentClient agent = agentOf(admin, Map.of());
        assertThat(first(admin).path("lastUsedAt").isNull()).isTrue();

        assertThat(works(agent)).isTrue();

        assertThat(first(admin).path("lastUsedAt").isNull()).isFalse();
        assertThat(first(admin).path("lastUsedAddress").asString()).isEqualTo("127.0.0.1");
        assertThat(first(admin).path("status").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void whenTokenIsRevoked_thenItStopsAtOnceAndStaysInTheList() {
        AgentClient agent = agentOf(admin, Map.of());
        String revoke = TOKENS + "/" + first(admin).path("id").asLong() + "/revoke";

        assertThat(admin.post(revoke, null).status()).isEqualTo(200);
        assertThat(admin.post(revoke, null).status()).isEqualTo(200);

        assertThat(works(agent)).isFalse();
        assertThat(first(admin).path("status").asString()).isEqualTo("REVOKED");
        assertThat(first(admin).path("revokedByName").asString()).isEqualTo("admin@guardian.test");
        assertThat(jdbc.sql("select count(*) from audit_event where action = 'AGENT_TOKEN_REVOKED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void whenTokenExpires_thenItStops() {
        AgentClient agent = agentOf(admin, Map.of("expiresInDays", 1));
        jdbc.sql(
                        "update agent_token set created_at = now() - interval '2 days', expires_at = now() - interval '1 second'")
                .update();

        assertThat(works(agent)).isFalse();
        assertThat(first(admin).path("status").asString()).isEqualTo("EXPIRED");
    }

    @Test
    void whenAccountChanges_thenItsTokensEndWithItsSessions() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        ApiClient asha = signIn("asha@guardian.test");
        AgentClient agent = agentOf(asha, Map.of());
        assertThat(works(agent)).isTrue();

        admin.patch("/api/v1/users/" + userId, Map.of("status", "INACTIVE"));

        assertThat(works(agent)).isFalse();
        admin.patch("/api/v1/users/" + userId, Map.of("status", "ACTIVE"));
        assertThat(works(agent)).isFalse();
        JsonNode token =
                admin.get(TOKENS + "/all?userId=" + userId).json().path("items").path(0);
        assertThat(token.path("status").asString()).isEqualTo("ACCOUNT_CHANGED");
        assertThat(token.path("userName").asString()).isEqualTo("asha@guardian.test");
    }

    @Test
    void whenTokenBelongsToSomebodyElse_thenOnlyAdministratorsSeeAndRevokeIt() {
        createToken(admin, Map.of());
        long tokenId = first(admin).path("id").asLong();
        ApiClient member = signedInAs("MEMBER");

        assertThat(member.get(TOKENS).json().path("items")).isEmpty();
        assertThat(member.get(TOKENS + "/all").status()).isEqualTo(403);
        assertThat(member.post(TOKENS + "/" + tokenId + "/revoke", null).status())
                .isEqualTo(404);

        createToken(member, Map.of("name", "Member"));
        long memberToken = first(member).path("id").asLong();
        assertThat(admin.get(TOKENS + "/all").json().path("items")).hasSize(2);
        assertThat(admin.post(TOKENS + "/" + memberToken + "/revoke", null).status())
                .isEqualTo(200);
    }

    @Test
    void whenRequestIsInvalid_thenNoTokenIsCreated() {
        long foreign = createProject("Foreign");
        ApiClient member = signedInAs("VIEWER");

        assertThat(member.post(TOKENS, Map.of("name", "x", "expiresInDays", 91)).status())
                .isEqualTo(400);
        assertThat(member.post(TOKENS, Map.of("name", " ")).status()).isEqualTo(400);
        assertThat(member.post(TOKENS, Map.of("name", "x", "projectIds", List.of()))
                        .status())
                .isEqualTo(400);
        assertThat(member.post(TOKENS, Map.of("name", "x", "projectIds", List.of(foreign)))
                        .status())
                .isEqualTo(404);
        forgetPasswordConfirmations();
        assertThat(member.post(TOKENS, Map.of("name", "x")).code()).isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(count("agent_token")).isZero();
    }

    @Test
    void whenPersonLosesProject_thenListOnlyHasItsId() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        ApiClient asha = signIn("asha@guardian.test");
        long lost = createProject("Partners");
        long kept = createProject("Payments");
        for (long project : new long[] {lost, kept}) {
            admin.put("/api/v1/projects/" + project + "/members/" + userId, Map.of("accessLevel", "EDITOR"));
        }
        agentOf(asha, Map.of("projectIds", List.of(lost, kept)));

        admin.delete("/api/v1/projects/" + lost + "/members/" + userId);
        admin.patch("/api/v1/projects/" + lost, Map.of("name", "Secret plan"));

        assertThat(first(asha).path("projects").toString())
                .isEqualTo("[{\"id\":%d,\"name\":\"Payments\"},{\"id\":%d,\"name\":null}]".formatted(kept, lost));
        assertThat(admin.get(TOKENS + "/all").json().at("/items/0/projects").toString())
                .contains("Secret plan");
    }

    @Test
    void whenOnlyProjectOfTokenIsDeleted_thenTokenReachesNothingInstead() {
        long projectId = createProject("Short");
        AgentClient agent = agentOf(admin, Map.of("projectIds", List.of(projectId)));
        assertThat(projectNames(agent)).containsExactly("Short");

        assertThat(admin.delete("/api/v1/projects/" + projectId).status()).isEqualTo(204);

        assertThat(projectNames(agent)).isEmpty();
        assertThat(first(admin).path("allFlows").asBoolean()).isFalse();
    }

    @Test
    void whenOptionsAreRead_thenTheySayWhereAgentsConnect() {
        JsonNode options = admin.get(TOKENS + "/options").json();

        assertThat(options.path("enabled").asBoolean()).isTrue();
        assertThat(options.path("url").asString()).isEqualTo("https://console.test/mcp");
    }

    private JsonNode first(ApiClient client) {
        return client.get(TOKENS).json().path("items").path(0);
    }

    private static List<String> projectNames(AgentClient agent) {
        return StreamSupport.stream(
                        agent.call("find_flows", Map.of())
                                .result()
                                .path("projects")
                                .spliterator(),
                        false)
                .map(project -> project.path("name").asString())
                .toList();
    }

    private static boolean works(AgentClient agent) {
        ApiClient.Response response = agent.send("tools/list", Map.of(), Map.of());
        assertThat(response.status()).isIn(200, 401);
        return response.status() == 200;
    }
}
