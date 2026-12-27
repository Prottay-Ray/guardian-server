package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class AuthorizationTest extends FlowIntegrationTest {

    private static final List<String> LEVELS = List.of("NONE", "VIEWER", "EDITOR", "MANAGER");
    private static final String FLOW = "/api/v1/flows/{flowId}";
    private static final String VERSIONS = FLOW + "/versions";
    private static final String SETTINGS = FLOW + "/environments/{environmentId}/settings";
    private static final String PROJECT = "/api/v1/projects/{projectId}";
    private static final String CREDENTIALS = "/api/v1/services/{serviceId}/credentials";
    private static final String NETWORKS = "/api/v1/services/{serviceId}/environments/{environmentId}/allowed-networks";
    private static final String SESSION = "/api/v1/editor-sessions/{id}";
    private static final Map<String, Object> TRIAL =
            Map.of("steps", List.of(Map.of("request", Map.of("method", "GET", "target", "/"))));
    private static final Map<String, Object> NEW_LEVEL = Map.of("accessLevel", "VIEWER");

    // Their rules depend on more than a level, so they have tests of their own.
    private static final Set<String> TESTED_SEPARATELY = Set.of(
            "POST /api/v1/projects",
            "POST /api/v1/agent-tokens",
            "POST /api/v1/agent-tokens/{tokenId}/revoke",
            "GET /api/v1/agent-connections/{requestId}",
            "POST /api/v1/agent-connections/{requestId}/approve",
            "POST /api/v1/agent-connections/{requestId}/deny",
            "POST /api/v1/editor-sessions",
            "POST /api/v1/editor-sessions/import",
            "GET " + SESSION,
            "DELETE " + SESSION,
            "PUT " + SESSION + "/graph",
            "POST " + SESSION + "/validate",
            "POST " + SESSION + "/try",
            "POST " + SESSION + "/save",
            "POST " + SESSION + "/finalize",
            "GET /api/v1/auth/csrf",
            "GET " + ApiPaths.AUTH_OPTIONS,
            "POST " + ApiPaths.FORGOT_PASSWORD,
            "POST /api/v1/auth/reauthenticate",
            "POST /api/v1/auth/change-password",
            "POST " + ApiPaths.SET_PASSWORD,
            "POST " + ApiPaths.SET_PASSWORD_CHECK,
            "POST " + ApiPaths.SSO_LOGOUT);

    private record Endpoint(String method, String template, String query, Object body) {

        Endpoint(String method, String template) {
            this(method, template, "", null);
        }

        Endpoint(String method, String template, Object body) {
            this(method, template, "", body);
        }
    }

    private static final List<Endpoint> FOR_EVERYONE = List.of(
            new Endpoint("GET", "/api/v1/auth/me"),
            new Endpoint("GET", "/api/v1/agent-tokens"),
            new Endpoint("GET", "/api/v1/agent-tokens/options"),
            new Endpoint("GET", "/api/v1/services"),
            new Endpoint("GET", "/api/v1/services/{id}"),
            new Endpoint("GET", "/api/v1/services/{serviceId}/connections"),
            new Endpoint("GET", "/api/v1/services/{id}/usage"),
            new Endpoint("GET", "/api/v1/environments"),
            new Endpoint("GET", "/api/v1/environments/{id}"),
            new Endpoint("GET", "/api/v1/environments/{id}/audiences"),
            new Endpoint("GET", "/api/v1/projects"),
            new Endpoint("GET", "/api/v1/flows"),
            new Endpoint("GET", "/api/v1/editor-sessions"));

    private static final List<Endpoint> FOR_ADMINS = List.of(
            new Endpoint("GET", "/api/v1/agent-tokens/all"),
            new Endpoint("GET", "/api/v1/audit-events"),
            new Endpoint("GET", "/api/v1/master-keys"),
            new Endpoint("POST", "/api/v1/master-keys/re-encrypt"),
            new Endpoint("GET", "/api/v1/users"),
            new Endpoint(
                    "POST", "/api/v1/users", Map.of("email", "x@guardian.test", "displayName", "x", "role", "MEMBER")),
            new Endpoint("GET", "/api/v1/users/{id}"),
            new Endpoint("PATCH", "/api/v1/users/{id}", Map.of()),
            new Endpoint("POST", "/api/v1/users/{id}/password-link"),
            new Endpoint("POST", "/api/v1/services", Map.of("name", "x")),
            new Endpoint("PUT", PROJECT + "/services/{serviceId}"),
            new Endpoint("DELETE", PROJECT + "/services/{serviceId}"),
            new Endpoint("PATCH", "/api/v1/services/{id}", Map.of()),
            new Endpoint("GET", CREDENTIALS),
            new Endpoint("POST", CREDENTIALS, IN_DEVELOPMENT),
            new Endpoint("POST", CREDENTIALS + "/rotate", IN_DEVELOPMENT),
            new Endpoint("POST", CREDENTIALS + "/{credentialId}/revoke"),
            new Endpoint("GET", NETWORKS),
            new Endpoint("GET", "/api/v1/services/{serviceId}/environments/{environmentId}/instances"),
            new Endpoint("PUT", NETWORKS, Map.of("revision", "", "networks", List.of())),
            new Endpoint("POST", "/api/v1/environments", Map.of("name", "x")),
            new Endpoint("PATCH", "/api/v1/environments/{id}", Map.of()),
            new Endpoint("DELETE", "/api/v1/environments/{id}"));

    // The requests either change nothing or fail after the access check, so every caller finds the same state.
    private static final Map<String, List<Endpoint>> ON_FLOW = Map.of(
            "VIEWER",
            List.of(
                    new Endpoint("GET", FLOW),
                    new Endpoint("GET", FLOW + "/publications"),
                    new Endpoint("GET", FLOW + "/environments/{environmentId}/rollout"),
                    new Endpoint("GET", FLOW + "/environments/{environmentId}/publication-check", "?versionId=1", null),
                    new Endpoint("GET", VERSIONS),
                    new Endpoint("GET", VERSIONS + "/{versionId}"),
                    new Endpoint("GET", VERSIONS + "/{versionId}/file"),
                    new Endpoint("GET", VERSIONS + "/diff", "?from=1&to=1", null),
                    new Endpoint("POST", VERSIONS + "/{versionId}/try", TRIAL)),
            "EDITOR",
            List.of(
                    new Endpoint("PATCH", FLOW, Map.of("description", "x")),
                    new Endpoint("DELETE", VERSIONS + "/{versionId}"),
                    new Endpoint("POST", SETTINGS, Map.of("versionId", 1)),
                    new Endpoint("PUT", SETTINGS + "/{settingId}", outdatedSetting()),
                    new Endpoint("POST", SETTINGS + "/{settingId}/start", Map.of("revision", 99)),
                    new Endpoint("POST", SETTINGS + "/{settingId}/cancel", Map.of("revision", 99)),
                    new Endpoint("POST", SETTINGS + "/{settingId}/remove", Map.of("revision", 99))),
            "MANAGER",
            List.of(
                    new Endpoint("PATCH", FLOW, Map.of("status", "ACTIVE")),
                    new Endpoint("PATCH", FLOW, Map.of("projectId", MAIN)),
                    new Endpoint("GET", FLOW + "/members"),
                    new Endpoint("GET", FLOW + "/access"),
                    new Endpoint("PUT", FLOW + "/members/{userId}", NEW_LEVEL),
                    new Endpoint("DELETE", FLOW + "/members/{userId}"),
                    new Endpoint("GET", FLOW + "/member-candidates", "?query=x", null)));

    private static final Map<String, List<Endpoint>> ON_PROJECT = Map.of(
            "VIEWER",
            List.of(new Endpoint("GET", PROJECT), new Endpoint("GET", PROJECT + "/services")),
            "EDITOR",
            List.of(),
            "MANAGER",
            List.of(
                    new Endpoint("PATCH", PROJECT, Map.of("description", "x")),
                    new Endpoint("DELETE", PROJECT),
                    new Endpoint("GET", PROJECT + "/members"),
                    new Endpoint("GET", PROJECT + "/access"),
                    new Endpoint("PUT", PROJECT + "/members/{userId}", NEW_LEVEL),
                    new Endpoint("DELETE", PROJECT + "/members/{userId}"),
                    new Endpoint("GET", PROJECT + "/member-candidates", "?query=x", null)));

    @Autowired
    @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping mappings;

    private Map<String, Long> ids;

    @BeforeEach
    void createResources() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version);
        long flowId = version.json().path("flowId").asLong();
        ids = Map.of(
                "flowId", flowId,
                "versionId", version.json().path("id").asLong(),
                "environmentId", DEVELOPMENT,
                "settingId", setting(flowId, DEVELOPMENT).path("id").asLong(),
                "projectId", MAIN,
                "serviceId", serviceId,
                "userId", createUser("target@guardian.test", "MEMBER"));
    }

    @Test
    void whenEndpointIsAdded_thenItsAccessIsTested() {
        Set<String> tested = Stream.of(
                        Stream.of(FOR_EVERYONE, FOR_ADMINS), ON_FLOW.values().stream(), ON_PROJECT.values().stream())
                .flatMap(groups -> groups.flatMap(List::stream))
                .map(endpoint -> endpoint.method() + " " + endpoint.template())
                .collect(Collectors.toSet());
        tested.addAll(TESTED_SEPARATELY);

        Set<String> existing = mappings.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getMethodsCondition().getMethods().stream()
                        .flatMap(method -> mapping.getPatternValues().stream().map(path -> method + " " + path)))
                .filter(endpoint -> endpoint.contains(" /api/v1/"))
                .collect(Collectors.toSet());

        assertThat(tested).containsExactlyInAnyOrderElementsOf(existing);
    }

    @Test
    void whenAccountIsNotAdmin_thenAdministrationIsForbidden() {
        ApiClient member = signedInAs("MANAGER");
        for (Endpoint endpoint : FOR_ADMINS) {
            assertThat(status(member, endpoint)).as(endpoint.toString()).isEqualTo(403);
            assertThat(status(admin, endpoint))
                    .as(endpoint.toString())
                    .isNotEqualTo(403)
                    .isLessThan(500);
        }
        for (Endpoint endpoint : FOR_EVERYONE) {
            assertThat(status(member, endpoint))
                    .as(endpoint.toString())
                    .isNotEqualTo(403)
                    .isLessThan(500);
        }
    }

    @Test
    void whenProjectLevelIsGiven_thenItDecidesOnProjectAndItsFlows() {
        for (String level : LEVELS) {
            ApiClient client = "NONE".equals(level) ? signedInAs("MEMBER") : signedInAs(level);
            assertLevel(client, level, ON_PROJECT);
            assertLevel(client, level, ON_FLOW);
        }
        assertLevel(admin, "MANAGER", ON_PROJECT);
        assertLevel(admin, "MANAGER", ON_FLOW);
    }

    @Test
    void whenFlowLevelIsGiven_thenItDecidesOnThatFlowOnly() {
        long otherFlow = finalizeNewFlow("Other", BookingFlow.graph(serviceId))
                .json()
                .path("flowId")
                .asLong();
        for (String level : LEVELS.subList(1, LEVELS.size())) {
            long userId = createUser(level + "-of-flow@guardian.test", "MEMBER");
            admin.put(
                    FLOW.replace("{flowId}", ids.get("flowId").toString()) + "/members/" + userId,
                    Map.of("accessLevel", level));
            ApiClient client = signIn(level + "-of-flow@guardian.test");

            assertLevel(client, "NONE", ON_PROJECT);
            assertLevel(client, level, ON_FLOW);
            assertThat(client.get("/api/v1/flows/" + otherFlow).status()).isEqualTo(404);
        }
    }

    @Test
    void whenRequestIsAnonymous_thenEveryEndpointRequiresSignIn() {
        ApiClient client = anonymous();
        Stream.of(Stream.of(FOR_EVERYONE, FOR_ADMINS), ON_FLOW.values().stream(), ON_PROJECT.values().stream())
                .flatMap(groups -> groups.flatMap(List::stream))
                .forEach(endpoint -> assertThat(status(client, endpoint))
                        .as(endpoint.toString())
                        .isEqualTo(401));
        assertThat(client.get("/v3/api-docs").status()).isEqualTo(401);
        for (String probe : List.of("", "/liveness", "/readiness")) {
            ApiClient.Response health = client.get("/actuator/health" + probe);
            assertThat(health.status()).as(probe).isEqualTo(200);
            assertThat(health.json().has("components")).as(probe).isFalse();
        }
    }

    private void assertLevel(ApiClient client, String level, Map<String, List<Endpoint>> endpoints) {
        endpoints.forEach((needed, group) -> group.forEach(endpoint -> {
            int status = status(client, endpoint);
            String description = "%s needs %s, called with %s".formatted(endpoint, needed, level);
            if ("NONE".equals(level)) {
                assertThat(status).as(description).isEqualTo(404);
            } else if (LEVELS.indexOf(level) < LEVELS.indexOf(needed)) {
                assertThat(status).as(description).isEqualTo(403);
            } else {
                assertThat(status).as(description).isNotIn(403, 404).isLessThan(500);
            }
        }));
    }

    private int status(ApiClient client, Endpoint endpoint) {
        String path = endpoint.template();
        for (Map.Entry<String, Long> id : ids.entrySet()) {
            path = path.replace("{" + id.getKey() + "}", id.getValue().toString());
        }
        path = path.replaceAll("\\{[^}]+}", "999");
        return client.sendJson(endpoint.method(), path + endpoint.query(), endpoint.body())
                .status();
    }

    private static Map<String, Object> outdatedSetting() {
        return Map.of(
                "revision",
                99,
                "versionId",
                1,
                "audienceIds",
                List.of(),
                "enforcementMode",
                "MONITOR",
                "enabled",
                true);
    }
}
