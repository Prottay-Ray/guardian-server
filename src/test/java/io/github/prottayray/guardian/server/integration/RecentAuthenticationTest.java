package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class RecentAuthenticationTest extends IntegrationTest {

    // Creating and changing accounts needs it only for some changes, which AuthenticationTest covers.
    private static final List<String> SENSITIVE = List.of(
            "POST /api/v1/services/{serviceId}/credentials",
            "POST /api/v1/services/{serviceId}/credentials/rotate",
            "POST /api/v1/services/{serviceId}/credentials/{credentialId}/revoke",
            "PUT /api/v1/services/{serviceId}/environments/{environmentId}/allowed-networks",
            "POST /api/v1/users/{id}/password-link",
            "POST /api/v1/agent-tokens",
            "POST /api/v1/agent-connections/{requestId}/approve",
            "POST /api/v1/master-keys/re-encrypt");

    @Autowired
    @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping mappings;

    @Test
    void whenEndpointIsSensitive_thenItNeedsRecentConfirmation() {
        assertThat(annotatedEndpoints()).containsExactlyInAnyOrderElementsOf(SENSITIVE);
    }

    @Test
    void whenPasswordWasNotConfirmedRecently_thenEverySensitiveEndpointAsksForIt() {
        ApiClient admin = signedInAs("ADMIN");
        forgetPasswordConfirmations();

        for (String endpoint : annotatedEndpoints()) {
            assertThat(call(admin, endpoint)).as(endpoint).isEqualTo("REAUTHENTICATION_REQUIRED");
        }

        admin.post("/api/v1/auth/reauthenticate", Map.of("password", PASSWORD));
        for (String endpoint : annotatedEndpoints()) {
            assertThat(call(admin, endpoint)).as(endpoint).isNotEqualTo("REAUTHENTICATION_REQUIRED");
        }
    }

    private List<String> annotatedEndpoints() {
        return mappings.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getValue().hasMethodAnnotation(RequiresRecentAuthentication.class))
                .map(Map.Entry::getKey)
                .flatMap(mapping -> mapping.getMethodsCondition().getMethods().stream()
                        .flatMap(method -> mapping.getPatternValues().stream().map(path -> method + " " + path)))
                .toList();
    }

    private static String call(ApiClient client, String endpoint) {
        String[] methodAndPath = endpoint.replaceAll("\\{[^}]+}", "999").split(" ");
        return client.sendJson(methodAndPath[0], methodAndPath[1], null).code();
    }
}
