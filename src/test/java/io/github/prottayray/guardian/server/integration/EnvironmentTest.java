package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class EnvironmentTest extends FlowIntegrationTest {

    private static final String ENVIRONMENTS = "/api/v1/environments";

    @Test
    void whenStagingEnvironmentIsAdded_thenItIsListedBeforeProduction() {
        ApiClient.Response created =
                admin.post(ENVIRONMENTS, Map.of("name", "Load test", "description", "For performance tests"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.json().path("type").asString()).isEqualTo("STAGING");
        assertThat(names()).containsExactly("Development", "Staging", "Load test", "Production");
    }

    @Test
    void whenNameIsTaken_thenItIsRejectedIgnoringCase() {
        long id = create("QA");

        assertThat(admin.post(ENVIRONMENTS, Map.of("name", "production")).code())
                .isEqualTo("CONFLICT");
        assertThat(admin.patch(ENVIRONMENTS + "/" + id, Map.of("name", "STAGING"))
                        .code())
                .isEqualTo("CONFLICT");
        assertThat(admin.patch(ENVIRONMENTS + "/" + id, Map.of("name", "qa")).status())
                .isEqualTo(200);
    }

    @Test
    void whenEnvironmentIsFixed_thenOnlyItsDescriptionChanges() {
        for (long id : List.of(DEVELOPMENT, PRODUCTION)) {
            String path = ENVIRONMENTS + "/" + id;

            assertThat(admin.patch(path, Map.of("name", "Live")).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.patch(path, Map.of("status", "INACTIVE")).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.patch(path, Map.of("protected", true)).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.delete(path).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.patch(path, Map.of("description", "Changed"))
                            .json()
                            .path("description")
                            .asString())
                    .isEqualTo("Changed");
        }
    }

    @Test
    void whenEnvironmentWasNeverUsed_thenItCanBeDeleted() {
        assertThat(admin.delete(ENVIRONMENTS + "/" + STAGING).status()).isEqualTo(204);

        assertThat(names()).containsExactly("Development", "Production");
    }

    @Test
    void whenEnvironmentHasCredentials_thenItCannotBeDeleted() {
        long serviceId = admin.post("/api/v1/services", Map.of("name", "payments"))
                .json()
                .path("id")
                .asLong();
        admin.post("/api/v1/services/" + serviceId + "/credentials", Map.of("environmentId", STAGING));

        assertThat(admin.delete(ENVIRONMENTS + "/" + STAGING).code()).isEqualTo("ENVIRONMENT_IN_USE");
    }

    @Test
    void whenEnvironmentIsProtected_thenOnlyManagersChangeWhatRunsThere() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        ApiClient editor = signedInAs("EDITOR");
        Map<String, Object> request =
                Map.of("versionId", version.json().path("id").asLong());
        assertThat(editor.post(settings(flowId, STAGING), request).status()).isEqualTo(201);

        assertThat(protect(STAGING, true).json().path("protected").asBoolean()).isTrue();
        JsonNode setting = setting(flowId, STAGING);
        String path = settings(flowId, STAGING) + "/" + setting.path("id").asLong();
        Map<String, Object> state = Map.of(
                "revision", setting.path("revision").asLong(),
                "versionId", version.json().path("id").asLong(),
                "enforcementMode", "MONITOR",
                "enabled", false,
                "audienceIds", List.of());
        for (ApiClient.Response refused : List.of(
                editor.post(settings(flowId, STAGING), request),
                editor.put(path, state),
                editor.post(path + "/remove", Map.of("revision", 0)))) {
            assertThat(refused.status()).isEqualTo(403);
            assertThat(refused.json().path("requiredLevel").asString()).isEqualTo("MANAGER");
        }
        assertThat(signedInAs("MANAGER").put(path, state).status()).isEqualTo(200);

        protect(STAGING, false);
        assertThat(editor.post(path + "/remove", Map.of("revision", 1)).status())
                .isEqualTo(200);
    }

    @Test
    void whenEnvironmentIsProtected_thenAgentNeverPublishesThere() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        protect(STAGING, true);
        AgentClient.Answer refused = agentOf(admin, Map.of())
                .call(
                        "publish_flow",
                        Map.of(
                                "flowId", version.json().path("flowId").asLong(),
                                "versionId", version.json().path("id").asLong(),
                                "versionRevision",
                                        version.json().path("revision").asLong(),
                                "environmentId", STAGING,
                                "audienceIds", List.of(),
                                "enforcementMode", "MONITOR",
                                "enabled", true));
        assertThat(refused.failed()).isTrue();
        assertThat(refused.text()).contains("Only a person can publish to a protected environment");
    }

    @Test
    void whenEnvironmentIsProtected_thenItHasNoAudiences() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        publish(version, STAGING, "team-a");
        ApiClient.Response refused = protect(STAGING, true);
        assertThat(refused.code()).isEqualTo("ENVIRONMENT_IN_USE");
        assertThat(refused.json().path("flows").get(0).path("id").asLong()).isEqualTo(flowId);

        JsonNode setting = setting(flowId, STAGING, "team-a");
        admin.post(
                settings(flowId, STAGING) + "/" + setting.path("id").asLong() + "/remove",
                Map.of("revision", setting.path("revision").asLong()));
        assertThat(protect(STAGING, true).status()).isEqualTo(200);
        assertThat(publish(version, STAGING, "team-a").code()).isEqualTo("INVALID_REQUEST");
        assertThat(publish(version, STAGING).status()).isEqualTo(201);
    }

    @Test
    void whenEnvironmentIsAdded_thenItIsOnlyProtectedOnRequest() {
        assertThat(admin.post(ENVIRONMENTS, Map.of("name", "Region 2", "protected", true))
                        .json()
                        .path("protected")
                        .asBoolean())
                .isTrue();
        List<Boolean> found = StreamSupport.stream(
                        admin.get(ENVIRONMENTS).json().path("items").spliterator(), false)
                .map(environment -> environment.path("protected").asBoolean())
                .toList();
        assertThat(found).containsExactly(false, false, true, true);
        assertThatThrownBy(() -> jdbc.sql("update environment set protected = true where type = 'DEVELOPMENT'")
                        .update())
                .hasMessageContaining("environment_development_is_open");
    }

    private ApiClient.Response protect(long id, boolean isProtected) {
        return admin.patch(ENVIRONMENTS + "/" + id, Map.of("protected", isProtected));
    }

    private long create(String name) {
        return admin.post(ENVIRONMENTS, Map.of("name", name)).json().path("id").asLong();
    }

    private List<String> names() {
        return StreamSupport.stream(admin.get(ENVIRONMENTS).json().path("items").spliterator(), false)
                .map(environment -> environment.path("name").asString())
                .toList();
    }
}
