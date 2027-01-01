package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.model.AgentGrant;
import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import io.github.prottayray.guardian.server.model.AgentSecret;
import io.github.prottayray.guardian.server.service.AgentGrantService;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import tools.jackson.databind.JsonNode;

class AgentRenewalTest extends FlowIntegrationTest {

    @Autowired
    private AgentGrantService grants;

    private AgentProgram program;

    @BeforeEach
    void register() {
        program = new AgentProgram(anonymous());
    }

    @Test
    void whenHourIsOver_thenProgramGetsNextTokenWithoutThePerson() {
        JsonNode first = program.connect(admin, Map.of("projectIds", List.of(MAIN), "readOnly", true));
        endNow("access_expires_at");
        assertThat(works(first)).isFalse();

        JsonNode second = program.refresh(first).json();

        assertThat(works(second)).isTrue();
        assertThat(works(first)).isFalse();
        assertThat(second.path("scope").asString()).isEqualTo("guardian:read");
        JsonNode listed = admin.get("/api/v1/agent-tokens").json().path("items");
        assertThat(listed).hasSize(1);
        assertThat(listed.at("/0/readOnly").asBoolean()).isTrue();
        assertThat(listed.at("/0/projects/0/id").asLong()).isEqualTo(MAIN);
        assertThat(works(program.refresh(second).json())).isTrue();
    }

    @Test
    void whenUsedRefreshTokenComesAgain_thenEverythingEnds() {
        JsonNode first = program.connect(admin, Map.of());
        JsonNode second = program.refresh(first).json();
        JsonNode third = program.refresh(second).json();

        assertInvalid(program.refresh(first));

        assertThat(works(third)).isFalse();
        assertInvalid(program.refresh(third));
        assertThat(jdbc.sql("select system_part from audit_event where action = 'AGENT_TOKEN_REVOKED'")
                        .query(String.class)
                        .list())
                .containsExactly("AGENT_SIGN_IN");
    }

    @Test
    void whenRefreshTokenIsUsedManyTimesAtOnce_thenOneTokenAtMostIsGivenOut() {
        JsonNode first = program.connect(admin, Map.of());

        List<Integer> statuses = Stream.generate(() -> first)
                .limit(8)
                .parallel()
                .map(same -> program.refresh(same).status())
                .toList();

        assertThat(statuses.stream().filter(status -> status == 200).count()).isLessThanOrEqualTo(1);
        assertThat(jdbc.sql("select count(*) from audit_event where action = 'AGENT_TOKEN_REVOKED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    // As two servers do it at the same time. Inside of one, Spring Security refuses the second request.
    @Test
    void whenTwoServersRenewTheSameToken_thenTheSecondEndsIt() {
        JsonNode first = program.connect(admin, Map.of());
        AgentGrant grant = grants.findRenewable(
                        AgentRefreshSecret.parse(first.path("refresh_token").asString())
                                .orElseThrow())
                .orElseThrow();
        renew(grant);

        assertThatThrownBy(() -> renew(grant)).isInstanceOf(OAuth2AuthenticationException.class);

        assertThat(jdbc.sql("select count(*) from agent_token where revoked_at is not null")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    private void renew(AgentGrant grant) {
        grants.renew(grant, AgentSecret.generate(), Instant.now().plusSeconds(60), AgentRefreshSecret.generate());
    }

    @Test
    void whenAnotherProgramHasTheRefreshToken_thenItGetsNothing() {
        JsonNode tokens = program.connect(admin, Map.of());
        AgentProgram other = new AgentProgram(anonymous(), "Other");

        assertThat(other.refresh(tokens).status()).isBetween(400, 401);
        assertThat(other.revoke(tokens.path("refresh_token").asString()).status())
                .isBetween(400, 401);

        assertThat(works(tokens)).isTrue();
    }

    @Test
    void whenProgramAsksForLess_thenItHearsThatThisIsNotPossibleAndKeepsWhatItHas() {
        JsonNode tokens = program.connect(admin, Map.of());

        assertThat(program.refresh(tokens, Map.of("scope", "guardian:read"))
                        .json()
                        .path("error")
                        .asString())
                .isEqualTo("invalid_scope");
        assertThat(program.refresh(tokens, Map.of("scope", "guardian:read guardian:write"))
                        .status())
                .isEqualTo(200);
    }

    @Test
    void whenProgramAsksForMoreThanItWasAllowed_thenItIsRefused() {
        JsonNode tokens = program.connect(admin, Map.of("readOnly", true));

        assertThat(program.refresh(tokens, Map.of("scope", "guardian:read guardian:write"))
                        .json()
                        .path("error")
                        .asString())
                .isEqualTo("invalid_scope");
    }

    @Test
    void whenTokenIsRevokedInTheConsole_thenItCannotBeRenewed() {
        JsonNode tokens = program.connect(admin, Map.of());
        long id = admin.get("/api/v1/agent-tokens").json().at("/items/0/id").asLong();

        admin.post("/api/v1/agent-tokens/" + id + "/revoke", null);

        assertThat(works(tokens)).isFalse();
        assertInvalid(program.refresh(tokens));
    }

    @Test
    void whenAccountChanges_thenItsProgramsCannotRenewTheirTokens() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        JsonNode tokens = program.connect(signIn("asha@guardian.test"), Map.of());

        admin.patch("/api/v1/users/" + userId, Map.of("status", "INACTIVE"));
        assertInvalid(program.refresh(tokens));

        admin.patch("/api/v1/users/" + userId, Map.of("status", "ACTIVE"));
        assertInvalid(program.refresh(tokens));
        assertThat(works(tokens)).isFalse();
    }

    @Test
    void whenTimeOfThePersonIsOver_thenProgramHasToAskAgain() {
        JsonNode tokens = program.connect(admin, Map.of("expiresInDays", 1));
        jdbc.sql("""
                        update agent_token set created_at = now() - interval '23 hours 50 minutes',
                          expires_at = now() + interval '10 minutes'
                        """).update();
        JsonNode last = program.refresh(tokens).json();
        assertThat(last.path("expires_in").asInt()).isBetween(500, 600);

        endNow("expires_at");

        assertThat(works(last)).isFalse();
        assertInvalid(program.refresh(last));
    }

    @Test
    void whenProgramSignsOut_thenItsTokensEndAndThePersonDidIt() {
        for (String kind : List.of("access_token", "refresh_token")) {
            JsonNode tokens = program.connect(admin, Map.of());

            assertThat(program.revoke(tokens.path(kind).asString()).status()).isEqualTo(200);

            assertThat(works(tokens)).as(kind).isFalse();
            assertInvalid(program.refresh(tokens));
        }
        assertThat(jdbc.sql("select actor_id is not null from audit_event where action = 'AGENT_TOKEN_REVOKED'")
                        .query(Boolean.class)
                        .list())
                .containsExactly(true, true);
        assertThat(program.revoke("unknown").status()).isEqualTo(200);
    }

    @Test
    void whenTokenComesFromTheConsole_thenNoProgramCanEndOrRenewIt() {
        String secret = createToken(admin, Map.of()).path("secret").asString();

        program.revoke(secret);
        assertInvalid(program.post(
                "/token",
                Map.of("grant_type", "refresh_token", "refresh_token", secret, "client_id", program.clientId())));

        assertThat(admin.get("/api/v1/agent-tokens")
                        .json()
                        .at("/items/0/status")
                        .asString())
                .isEqualTo("ACTIVE");
    }

    @Test
    void whenRefreshTokenIsUsedAsAccessToken_thenItOpensNothing() {
        String refresh = program.connect(admin, Map.of()).path("refresh_token").asString();

        assertThat(anonymous()
                        .get("/mcp", Map.of("Authorization", "Bearer " + refresh))
                        .status())
                .isEqualTo(401);
    }

    // A second ago, because the server has another clock, which only counts whole milliseconds.
    private void endNow(String column) {
        jdbc.sql("update agent_token set " + column + " = now() - interval '1 second'")
                .update();
    }

    private boolean works(JsonNode tokens) {
        return program.agent(tokens).send("tools/list", Map.of(), Map.of()).status() == 200;
    }

    private static void assertInvalid(ApiClient.Response response) {
        assertThat(response.status()).isEqualTo(400);
        assertThat(response.json().path("error").asString()).isEqualTo("invalid_grant");
    }
}
