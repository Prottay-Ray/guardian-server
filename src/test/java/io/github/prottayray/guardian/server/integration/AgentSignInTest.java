package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.util.Base64Url;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

class AgentSignInTest extends FlowIntegrationTest {

    private static final String METADATA = "/.well-known/oauth-authorization-server/mcp";
    private static final String SERVER = "https://console.test/mcp";

    private AgentProgram program;

    @BeforeEach
    void register() {
        program = new AgentProgram(anonymous());
    }

    @Test
    void whenPersonAgrees_thenProgramWorksForThemWithinWhatTheyAllowed() {
        String code = program.getCode(
                admin, Map.of("name", "Laptop", "expiresInDays", 7, "projectIds", List.of(MAIN), "readOnly", true));
        JsonNode tokens = program.exchange(code).json();

        assertThat(tokens.path("token_type").asString()).isEqualTo("Bearer");
        assertThat(tokens.path("scope").asString()).isEqualTo("guardian:read");
        assertThat(tokens.path("expires_in").asInt()).isBetween(3500, 3600);
        assertThat(program.agent(tokens).call("find_flows", Map.of()).failed()).isFalse();
        JsonNode listed = admin.get("/api/v1/agent-tokens").json().at("/items/0");
        assertThat(listed.path("name").asString()).isEqualTo("Laptop");
        assertThat(listed.path("clientName").asString()).isEqualTo("Claude Code");
        assertThat(listed.path("browserSignIn").asBoolean()).isTrue();
        assertThat(listed.path("readOnly").asBoolean()).isTrue();
        assertThat(listed.at("/projects/0/id").asLong()).isEqualTo(MAIN);
        assertThat(jdbc.sql("select extract(epoch from expires_at - created_at)::bigint / 86400 from agent_token")
                        .query(Long.class)
                        .single())
                .isEqualTo(7);
        assertThat(jdbc.sql("select actor_id from audit_event where action = 'AGENT_TOKEN_CREATED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(listed.path("userId").asLong());
    }

    @Test
    void whenProgramAsks_thenPersonSeesWhatForAndWhereTheyGoNext() {
        JsonNode shown = admin.get(AgentProgram.CONNECTIONS + program.askForRequest(Map.of()))
                .json();

        assertThat(shown.path("clientName").asString()).isEqualTo("Claude Code");
        assertThat(shown.path("clientHost").isNull()).isTrue();
        assertThat(shown.path("returnsTo").asString()).isEqualTo("localhost");
        assertThat(shown.path("returnsToOwnComputer").asBoolean()).isTrue();
        assertThat(shown.path("readOnly").asBoolean()).isFalse();
        assertThat(Instant.parse(shown.path("expiresAt").asString()))
                .isBetween(Instant.now().plusSeconds(500), Instant.now().plusSeconds(601));
    }

    @Test
    void whenSomethingIsStored_thenNobodyCanUseItToSignIn() {
        String request = program.askForRequest(Map.of());
        assertThat(redis.keys("*").toString()).contains("AUTH:AGENT_REQUESTS:").doesNotContain(request);

        String code = AgentProgram.approve(admin, request, Map.of());
        assertThat(redis.keys("*").toString()).contains("AUTH:AGENT_CONSENTS:").doesNotContain(code, "AGENT_REQUESTS");

        JsonNode tokens = program.exchange(code).json();
        String stored = jdbc.sql("select row_to_json(t)::text from agent_token t")
                .query(String.class)
                .single();
        assertThat(stored)
                .doesNotContain(
                        tokens.path("access_token").asString(),
                        tokens.path("refresh_token").asString(),
                        program.clientId());
        assertThat(redis.keys("AUTH:AGENT_*"))
                .hasSize(1)
                .allSatisfy(key -> assertThat(redis.getExpire(key)).isBetween(1L, 600L));
    }

    @Test
    void whenProgramHasNoToken_thenItFindsOutHowToGetOne() {
        ApiClient client = anonymous();
        String hint = client.post("/mcp", Map.of())
                .headers()
                .firstValue("WWW-Authenticate")
                .orElseThrow();
        assertThat(hint)
                .isEqualTo(
                        "Bearer resource_metadata=\"https://console.test/.well-known/oauth-protected-resource/mcp\", "
                                + "scope=\"guardian:read guardian:write\"");

        JsonNode resource =
                client.get("/.well-known/oauth-protected-resource/mcp").json();
        assertThat(resource.path("resource").asString()).isEqualTo(SERVER);
        assertThat(resource.at("/authorization_servers/0").asString()).isEqualTo(SERVER);
        JsonNode signIn = client.get(METADATA).json();
        assertThat(signIn.path("issuer").asString()).isEqualTo(SERVER);
        assertThat(signIn.path("authorization_endpoint").asString()).isEqualTo(SERVER + "/oauth/authorize");
        assertThat(signIn.path("token_endpoint").asString()).isEqualTo(SERVER + "/oauth/token");
        assertThat(signIn.path("code_challenge_methods_supported").toString()).isEqualTo("[\"S256\"]");
        assertThat(signIn.path("client_id_metadata_document_supported").asBoolean())
                .isFalse();
    }

    @Test
    void whenProgramLiesAboutItsName_thenItIsOneVisibleLineAndNotVerified() {
        AgentProgram liar =
                new AgentProgram(anonymous(), "Claude\u202E Code\r\n\u200B(checked by Guardian)" + "x".repeat(500));

        JsonNode shown = admin.get(AgentProgram.CONNECTIONS + liar.askForRequest(Map.of()))
                .json();

        assertThat(shown.path("clientName").asString())
                .startsWith("Claude Code (checked by Guardian)xxx")
                .hasSize(128);
        assertThat(shown.path("clientHost").isNull()).isTrue();
    }

    @Test
    void whenProgramRegisters_thenOnlyAddressesOnTheComputerOfThePersonCountAndNothingIsStored() {
        ApiClient.Response registered = AgentProgram.register(
                anonymous(),
                Map.of(
                        "redirect_uris",
                        List.of(
                                "http://127.0.0.1/a",
                                "http://[::1]:8123/b",
                                "https://evil.test/callback",
                                "http://localhost.evil.test/",
                                "http://localhost@evil.test/",
                                "http://10.0.0.1/",
                                "cursor://anysphere/callback",
                                "javascript:alert(1)",
                                "not an address"),
                        "unknown_field",
                        true));

        assertThat(registered.status()).isEqualTo(201);
        assertThat(registered.json().path("redirect_uris").toString())
                .isEqualTo("[\"http://127.0.0.1/a\",\"http://[::1]:8123/b\"]");
        assertThat(registered.json().path("token_endpoint_auth_method").asString())
                .isEqualTo("none");
        assertThat(redis.keys("AUTH:AGENT_*")).isEmpty();
        assertThat(count("agent_token")).isZero();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{\"redirect_uris\":[\"https://evil.test/\"]}|invalid_redirect_uri",
                "{\"redirect_uris\":[]}|invalid_redirect_uri",
                "{\"redirect_uris\":[null]}|invalid_redirect_uri",
                "{}|invalid_redirect_uri",
                "null|invalid_client_metadata",
                "[1]|invalid_client_metadata",
                "{\"redirect_uris\"|invalid_client_metadata",
            })
    void whenRegistrationIsNotUsable_thenProgramHearsWhy(String description, String error) {
        ApiClient.Response refused =
                anonymous().send("POST", AgentProgram.OAUTH + "/register", description, "application/json", Map.of());

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.json().path("error").asString()).isEqualTo(error);
    }

    @Test
    void whenRegistrationIsTooLong_thenItIsRefused() {
        Map<String, Object> description =
                Map.of("client_name", "x".repeat(20_000), "redirect_uris", List.of("http://localhost/"));

        assertThat(AgentProgram.register(anonymous(), description).status()).isEqualTo(400);
    }

    @ParameterizedTest
    @CsvSource({
        "client_id, bm90IGEgcHJvZ3JhbQ, CLIENT_UNKNOWN",
        "client_id, bnVsbA, CLIENT_UNKNOWN",
        "client_id, https://claude.ai/oauth/metadata, CLIENT_NOT_ALLOWED",
        "client_id, http://claude.ai/oauth/metadata, CLIENT_UNKNOWN",
        "redirect_uri, https://evil.test/callback, REDIRECT_NOT_ALLOWED",
        "redirect_uri, http://localhost:53211/other, REDIRECT_NOT_ALLOWED",
        "redirect_uri, http://localhost:53211/callback?x=1, REDIRECT_NOT_ALLOWED",
        "redirect_uri, http://evil.test@localhost:53211/callback, REDIRECT_NOT_ALLOWED",
        "redirect_uri, http://127.0.0.1:53211/callback, REDIRECT_NOT_ALLOWED",
        "redirect_uri, , REDIRECT_NOT_ALLOWED",
        "response_type, token, REQUEST_INVALID",
        "scope, openid, REQUEST_INVALID",
        "resource, https://other.test/mcp, REQUEST_INVALID",
        "code_challenge, , REQUEST_INVALID",
        "code_challenge_method, plain, REQUEST_INVALID",
        "code_challenge_method, , REQUEST_INVALID",
    })
    void whenRequestIsNotAllowed_thenPersonSeesWhyInTheConsoleAndStaysThere(String name, String value, String error) {
        Map<String, String> change = new HashMap<>();
        change.put(name, value);

        assertThat(program.ask(change)).isEqualTo(AgentProgram.PAGE + "?error=" + error);
        assertThat(redis.keys("AUTH:AGENT_*")).isEmpty();
    }

    @Test
    void whenProgramWritesItsOwnId_thenSameRulesHold() {
        String forged = Base64Url.encode(
                "{\"name\":\"x\",\"host\":\"claude.ai\",\"redirectUris\":[\"https://evil.test/\",\"http://localhost/callback\"]}"
                        .getBytes(StandardCharsets.UTF_8));

        assertThat(program.ask(Map.of("client_id", forged, "redirect_uri", "https://evil.test/")))
                .endsWith("?error=REDIRECT_NOT_ALLOWED");
        String request = program.askForRequest(Map.of("client_id", forged));
        assertThat(admin.get(AgentProgram.CONNECTIONS + request)
                        .json()
                        .path("clientHost")
                        .isNull())
                .isTrue();
    }

    @Test
    void whenPersonAnswers_thenProgramKnowsWhoAnsweredWhat() {
        Map<String, String> agreed = AgentProgram.parameters(answer("approve", Map.of("name", "Laptop")));
        assertThat(agreed).containsOnlyKeys("code", "state", "iss");
        assertThat(agreed).containsEntry("state", "of the program & only it").containsEntry("iss", SERVER);

        String address = answer("deny", null);
        assertThat(address).startsWith(AgentProgram.CALLBACK + "?");
        assertThat(AgentProgram.parameters(address))
                .containsOnly(
                        Map.entry("error", "access_denied"),
                        Map.entry("state", "of the program & only it"),
                        Map.entry("iss", SERVER));
        assertThat(count("agent_token")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"approve", "deny"})
    void whenRequestWasAnswered_thenItIsGone(String second) {
        String request = program.askForRequest(Map.of());
        AgentProgram.approve(admin, request, Map.of());

        assertThat(admin.get(AgentProgram.CONNECTIONS + request).code()).isEqualTo("NOT_FOUND");
        assertThat(admin.post(AgentProgram.CONNECTIONS + request + "/" + second, Map.of("name", "x"))
                        .code())
                .isEqualTo("NOT_FOUND");
        assertThat(admin.get(AgentProgram.CONNECTIONS + "unknown").code()).isEqualTo("NOT_FOUND");
    }

    @Test
    void whenRequestIsAnsweredManyTimesAtOnce_thenOneAnswerCounts() {
        String address = AgentProgram.CONNECTIONS + program.askForRequest(Map.of()) + "/approve";

        List<Integer> statuses = Stream.generate(() -> address)
                .limit(8)
                .parallel()
                .map(same -> admin.post(same, Map.of("name", "Laptop")).status())
                .toList();

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 404);
    }

    @Test
    void whenPersonDidNotSignInRecently_thenTheyConfirmTheirPassword() {
        String request = program.askForRequest(Map.of());
        forgetPasswordConfirmations();

        assertThat(admin.post(AgentProgram.CONNECTIONS + request + "/approve", Map.of("name", "x"))
                        .code())
                .isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(anonymous().get(AgentProgram.CONNECTIONS + request).status()).isEqualTo(401);

        admin.post("/api/v1/auth/reauthenticate", Map.of("password", PASSWORD));
        assertThat(AgentProgram.approve(admin, request, Map.of())).isNotEmpty();
    }

    @Test
    void whenProgramOnlyAsksForReading_thenPersonCannotGiveMore() {
        String request = program.askForRequest(Map.of("scope", "guardian:read"));
        assertThat(admin.get(AgentProgram.CONNECTIONS + request)
                        .json()
                        .path("readOnly")
                        .asBoolean())
                .isTrue();

        JsonNode tokens = program.exchange(AgentProgram.approve(admin, request, Map.of("readOnly", false)))
                .json();

        assertThat(tokens.path("scope").asString()).isEqualTo("guardian:read");
        assertThat(admin.get("/api/v1/agent-tokens")
                        .json()
                        .at("/items/0/readOnly")
                        .asBoolean())
                .isTrue();
    }

    @Test
    void whenPersonDoesNotSeeProject_thenTheyCannotGiveItAndCanAnswerAgain() {
        long other = createProject("Other");
        ApiClient viewer = signedInAs("VIEWER");
        String request = program.askForRequest(Map.of());

        assertThat(viewer.post(
                                AgentProgram.CONNECTIONS + request + "/approve",
                                Map.of("name", "x", "projectIds", List.of(other)))
                        .code())
                .isEqualTo("NOT_FOUND");
        assertThat(AgentProgram.approve(viewer, request, Map.of("projectIds", List.of(MAIN))))
                .isNotEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "code_verifier, another-verifier-that-somebody-guessed-0123456789, invalid_grant",
        "redirect_uri, http://localhost:9/callback, invalid_grant",
        "resource, https://other.test/mcp, invalid_target",
        "code_verifier, , invalid_client",
    })
    void whenCodeIsStolen_thenItIsUselessWithoutWhatOnlyTheProgramKnows(String name, String value, String error) {
        String code = program.getCode(admin, Map.of());
        Map<String, String> change = new HashMap<>();
        change.put(name, value);

        ApiClient.Response refused = program.exchange(code, change);

        assertThat(refused.status()).isBetween(400, 401);
        assertThat(refused.json().path("error").asString()).as(refused.text()).isEqualTo(error);
        assertThat(count("agent_token")).isZero();
    }

    @Test
    void whenAnotherProgramSendsCode_thenNobodyCanUseItAnyMore() {
        String code = program.getCode(admin, Map.of());
        AgentProgram other = new AgentProgram(anonymous(), "Other");

        assertThat(other.exchange(code).json().path("error").asString()).isEqualTo("invalid_grant");
        assertThat(program.exchange(code).json().path("error").asString()).isEqualTo("invalid_grant");
        assertThat(count("agent_token")).isZero();
    }

    @Test
    void whenCodeIsUsedTwice_thenWhatTheFirstUseGotEnds() {
        String code = program.getCode(admin, Map.of());
        JsonNode tokens = program.exchange(code).json();
        assertThat(works(program.agent(tokens))).isTrue();

        assertThat(program.exchange(code).json().path("error").asString()).isEqualTo("invalid_grant");

        assertThat(works(program.agent(tokens))).isFalse();
        assertThat(program.refresh(tokens).json().path("error").asString()).isEqualTo("invalid_grant");
        JsonNode listed = admin.get("/api/v1/agent-tokens").json().at("/items/0");
        assertThat(listed.path("status").asString()).isEqualTo("REVOKED");
        assertThat(listed.path("revokedByName").isNull()).isTrue();
        assertThat(jdbc.sql("select system_part from audit_event where action = 'AGENT_TOKEN_REVOKED'")
                        .query(String.class)
                        .single())
                .isEqualTo("AGENT_SIGN_IN");
    }

    @Test
    void whenCodeIsUsedManyTimesAtOnce_thenOneTokenAtMostIsGivenOut() {
        String code = program.getCode(admin, Map.of());

        List<Integer> statuses = Stream.generate(() -> code)
                .limit(8)
                .parallel()
                .map(same -> program.exchange(same).status())
                .toList();

        // The other requests can already have ended what the first one got.
        assertThat(statuses.stream().filter(status -> status == 200).count()).isLessThanOrEqualTo(1);
        assertThat(count("agent_token")).isEqualTo(1);
    }

    @Test
    void whenOneMinutePassed_thenCodeIsTooOld() {
        String code = program.getCode(admin, Map.of());
        String key = redis.keys("AUTH:AGENT_CONSENTS:*").iterator().next();
        String consent = redis.<String, String>opsForHash().get(key, "consent");
        redis.opsForHash().put(key, "consent", consent.replaceFirst("\"expiresAtMs\":\\d+", "\"expiresAtMs\":1000"));

        assertThat(program.exchange(code).json().path("error").asString()).isEqualTo("invalid_grant");
        assertThat(count("agent_token")).isZero();
    }

    @Test
    void whenAccountChangesBeforeTheFirstToken_thenThereIsNone() {
        long userId = createUser("asha@guardian.test", "MEMBER");
        String code = program.getCode(signIn("asha@guardian.test"), Map.of());
        admin.patch("/api/v1/users/" + userId, Map.of("status", "INACTIVE"));

        assertThat(program.exchange(code).json().path("error").asString()).isEqualTo("invalid_grant");
        assertThat(count("agent_token")).isZero();
    }

    @Test
    void whenAddressIsNotPartOfTheSignIn_thenItDoesNotExist() {
        List<Integer> statuses = Stream.of("/device_authorization", "/introspect", "/jwks", "/authorize")
                .map(path -> admin.post(AgentProgram.OAUTH + path, Map.of()).status())
                .toList();

        assertThat(statuses).containsOnly(404);
        assertThat(anonymous().get("/oauth2/authorize").status()).isEqualTo(401);
        assertThat(anonymous().get("/.well-known/openid-configuration").status())
                .isEqualTo(401);
    }

    private String answer(String how, Map<String, Object> body) {
        ApiClient.Response response =
                admin.post(AgentProgram.CONNECTIONS + program.askForRequest(Map.of()) + "/" + how, body);
        assertThat(response.status()).as(response.text()).isEqualTo(200);
        return response.json().path("redirectTo").asString();
    }

    private static boolean works(AgentClient agent) {
        return agent.send("tools/list", Map.of(), Map.of()).status() == 200;
    }
}
