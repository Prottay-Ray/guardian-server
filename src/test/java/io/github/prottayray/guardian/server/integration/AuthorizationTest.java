package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthorizationTest extends IntegrationTest {

    private static final List<String> EVERYONE = List.of("ADMIN", "EDITOR", "VIEWER");
    private static final List<String> EDITORS = List.of("ADMIN", "EDITOR");
    private static final List<String> ADMINS = List.of("ADMIN");

    private record Endpoint(String method, String path, List<String> roles) {}

    private static final String SESSION = "/api/v1/editor-sessions/" + new UUID(0, 0);

    private static final List<Endpoint> ENDPOINTS = List.of(
            new Endpoint("GET", "/api/v1/auth/me", EVERYONE),
            new Endpoint("GET", "/api/v1/users", ADMINS),
            new Endpoint("POST", "/api/v1/users", ADMINS),
            new Endpoint("GET", "/api/v1/users/999", ADMINS),
            new Endpoint("PATCH", "/api/v1/users/999", ADMINS),
            new Endpoint("POST", "/api/v1/users/999/password-link", ADMINS),
            new Endpoint("GET", "/api/v1/services", EVERYONE),
            new Endpoint("GET", "/api/v1/services/999", EVERYONE),
            new Endpoint("POST", "/api/v1/services", ADMINS),
            new Endpoint("PATCH", "/api/v1/services/999", ADMINS),
            new Endpoint("GET", "/api/v1/services/999/credentials", ADMINS),
            new Endpoint("POST", "/api/v1/services/999/credentials", ADMINS),
            new Endpoint("POST", "/api/v1/services/999/credentials/rotate", ADMINS),
            new Endpoint("POST", "/api/v1/services/999/credentials/1/revoke", ADMINS),
            new Endpoint("GET", "/api/v1/flows", EVERYONE),
            new Endpoint("GET", "/api/v1/flows/999", EVERYONE),
            new Endpoint("GET", "/api/v1/flows/999/versions", EVERYONE),
            new Endpoint("GET", "/api/v1/flows/999/versions/1", EVERYONE),
            new Endpoint("GET", "/api/v1/flows/999/versions/diff?from=1&to=2", EVERYONE),
            new Endpoint("GET", "/api/v1/flows/999/publications", EVERYONE),
            new Endpoint("PATCH", "/api/v1/flows/999", EDITORS),
            new Endpoint("DELETE", "/api/v1/flows/999/versions/1", EDITORS),
            new Endpoint("POST", "/api/v1/flows/999/versions/1/publish", EDITORS),
            new Endpoint("POST", "/api/v1/editor-sessions", EDITORS),
            new Endpoint("GET", SESSION, EDITORS),
            new Endpoint("DELETE", SESSION, EDITORS),
            new Endpoint("PUT", SESSION + "/graph", EDITORS),
            new Endpoint("POST", SESSION + "/validate", EDITORS),
            new Endpoint("POST", SESSION + "/save", EDITORS),
            new Endpoint("POST", SESSION + "/finalize", EDITORS));

    @Test
    void whenRoleLacksPermission_thenEndpointIsForbidden() {
        for (String role : EVERYONE) {
            ApiClient client = signedInAs(role);
            for (Endpoint endpoint : ENDPOINTS) {
                // An empty body fails validation only after authorization, so 403 always means a missing role.
                int status = client.sendJson(endpoint.method(), endpoint.path(), bodyFor(endpoint))
                        .status();
                assertThat(status == 403)
                        .as("%s %s as %s returned %d", endpoint.method(), endpoint.path(), role, status)
                        .isEqualTo(!endpoint.roles().contains(role));
                assertThat(status).isLessThan(500);
            }
        }
    }

    @Test
    void whenRequestIsAnonymous_thenEveryEndpointRequiresSignIn() {
        ApiClient client = anonymous();
        for (Endpoint endpoint : ENDPOINTS) {
            assertThat(client.sendJson(endpoint.method(), endpoint.path(), bodyFor(endpoint))
                            .status())
                    .as("%s %s", endpoint.method(), endpoint.path())
                    .isEqualTo(401);
        }
        assertThat(client.get("/v3/api-docs").status()).isEqualTo(401);
        assertThat(client.get("/actuator/health").status()).isEqualTo(200);
    }

    private static Object bodyFor(Endpoint endpoint) {
        return switch (endpoint.path()) {
            case "/api/v1/users" -> Map.of("email", "x@guardian.test", "displayName", "x", "role", "VIEWER");
            case "/api/v1/services" -> Map.of("name", "x");
            case "/api/v1/editor-sessions" -> Map.of("name", "x");
            default -> endpoint.path().startsWith(SESSION) ? Map.of("editRevision", 0, "graph", Map.of()) : Map.of();
        };
    }
}
