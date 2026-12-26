package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

// A flow can block requests of its services. So nobody may bring a service into a project on their own.
class ServiceAccessTest extends FlowIntegrationTest {
    private static final String SERVICES = "/api/v1/services";

    @Test
    void whenManagerAssignsService_thenTheyAreSentToAnAdministrator() {
        long foreign = createUnassignedService("payments");
        ApiClient manager = signedInAs("MANAGER");
        long own = manager.post("/api/v1/projects", Map.of("name", "Own"))
                .json()
                .path("id")
                .asLong();
        for (String assignment : List.of(assignment(MAIN, foreign), assignment(own, foreign))) {
            ApiClient.Response rejected = manager.put(assignment, null);
            assertThat(rejected.status()).isEqualTo(403);
            assertThat(rejected.code()).isEqualTo("ACCESS_DENIED");
            assertThat(rejected.json().path("detail").asString()).contains("Ask one");
            assertThat(rejected.json().has("requiredLevel")).isFalse();
        }
        assertThat(manager.delete(assignment(MAIN, serviceId)).status()).isEqualTo(403);
        assertThat(names(admin.get("/api/v1/projects/" + MAIN + "/services").json()))
                .containsExactly("booking");
        assertThat(signedInAs("MEMBER").put(assignment(MAIN, foreign), null).status())
                .isEqualTo(404);
    }

    @Test
    void whenServiceIsOfAnotherProject_thenMemberDoesNotSeeItAnywhere() {
        long foreign = createUnassignedService("payments");
        assign(foreign, createProject("Payments"));
        ApiClient viewer = signedInAs("VIEWER");
        assertThat(names(viewer.get(SERVICES).json())).containsExactly("booking");
        for (String path : List.of("", "/usage", "/connections")) {
            assertThat(viewer.get(SERVICES + "/" + foreign + path).status())
                    .as(path)
                    .isEqualTo(404);
            assertThat(viewer.get(SERVICES + "/" + serviceId + path).status())
                    .as(path)
                    .isEqualTo(200);
        }
        assertThat(names(signedInAs("MEMBER").get(SERVICES).json())).isEmpty();
        assertThat(names(admin.get(SERVICES).json())).containsExactly("booking", "payments");
    }

    @Test
    void whenMemberOnlyHasFlow_thenTheySeeTheServicesOfItsProject() {
        long flowId = finalizeNewFlow("Booking", BookingFlow.graph(serviceId))
                .json()
                .path("flowId")
                .asLong();
        createUnassignedService("payments");
        ApiClient member = signedInAs("MEMBER");
        admin.put("/api/v1/flows/" + flowId + "/members/" + idOf(member), Map.of("accessLevel", "VIEWER"));
        assertThat(names(member.get(SERVICES).json())).containsExactly("booking");
        assertThat(member.get(SERVICES + "/" + serviceId).status()).isEqualTo(200);
    }

    @Test
    void whenSeveralProjectsUseService_thenAllAreNamedButOnlyVisibleFlows() {
        long other = createProject("Another");
        assign(serviceId, other);
        ApiClient.Response own = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        ApiClient.Response foreign = finalizeNewFlow("Secret plan", BookingFlow.graph(serviceId));
        finalizeNewFlow("Not published", BookingFlow.graph(serviceId));
        publish(own);
        publish(foreign);
        long foreignFlow = foreign.json().path("flowId").asLong();
        assertThat(admin.patch("/api/v1/flows/" + foreignFlow, Map.of("projectId", other))
                        .status())
                .isEqualTo(200);

        ApiClient.Response seen = signedInAs("VIEWER").get(SERVICES + "/" + serviceId + "/usage");
        JsonNode another = seen.json().path("projects").get(0);
        JsonNode main = seen.json().path("projects").get(1);
        assertThat(another.path("name").asString()).isEqualTo("Another");
        assertThat(another.path("visible").asBoolean()).isFalse();
        assertThat(another.path("flows").isEmpty()).isTrue();
        assertThat(another.path("hasHiddenFlows").asBoolean()).isTrue();
        assertThat(main.path("visible").asBoolean()).isTrue();
        assertThat(names(main.path("flows"))).containsExactly("Booking");
        assertThat(main.path("hasHiddenFlows").asBoolean()).isFalse();
        assertThat(seen.text()).doesNotContain("Secret plan", "Not published");
        assertThatAdministratorSeesFlow(foreignFlow, "Secret plan");
    }

    // The project named Another comes first.
    private void assertThatAdministratorSeesFlow(long foreignFlow, String name) {
        JsonNode complete =
                admin.get(SERVICES + "/" + serviceId + "/usage").json().path("projects");
        assertThat(names(complete.get(0).path("flows"))).containsExactly(name);
        switchOff(foreignFlow);
        assertThat(admin.get(SERVICES + "/" + serviceId + "/usage")
                        .json()
                        .path("projects")
                        .get(0)
                        .path("flows")
                        .isEmpty())
                .isTrue();
    }

    @Test
    void whenOnlyEarlierVersionUsesService_thenItsFlowIsStillNamed() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(first);
        publish(finalizeNextVersion(
                first.json().path("flowId").asLong(), BookingFlow.graph(createService("payments"))));
        JsonNode usage = admin.get(SERVICES + "/" + serviceId + "/usage").json();
        assertThat(names(usage.path("projects").get(0).path("flows"))).containsExactly("Booking");
    }

    private static long idOf(ApiClient client) {
        return client.get("/api/v1/auth/me").json().path("id").asLong();
    }

    private static String assignment(long projectId, long id) {
        return "/api/v1/projects/" + projectId + "/services/" + id;
    }

    private static List<String> names(JsonNode found) {
        JsonNode items = found.has("items") ? found.path("items") : found;
        return StreamSupport.stream(items.spliterator(), false)
                .map(item -> item.path("name").asString())
                .toList();
    }
}
