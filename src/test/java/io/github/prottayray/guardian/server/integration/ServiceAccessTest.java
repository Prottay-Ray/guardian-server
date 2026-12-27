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

    // The log and the metrics of the service name these flows anyway.
    @Test
    void whenFlowIsOfAnotherProject_thenItIsNamedWithSomebodyToAskButNotItsContent() {
        long other = createProjectWithManagers();
        ApiClient.Response own = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        ApiClient.Response foreign = finalizeNewFlow("Refunds", BookingFlow.graph(serviceId));
        finalizeNewFlow("Not published", BookingFlow.graph(serviceId));
        publish(own);
        publish(foreign, STAGING, "team-a");
        long foreignFlow = foreign.json().path("flowId").asLong();
        change(foreignFlow, setting(foreignFlow, STAGING, "team-a"), Map.of("enforcementMode", "ENFORCE"));
        admin.patch("/api/v1/flows/" + foreignFlow, Map.of("projectId", other));

        ApiClient.Response seen = signedInAs("VIEWER").get(SERVICES + "/" + serviceId + "/usage");

        JsonNode another = seen.json().path("projects").get(0);
        assertThat(another.path("name").asString()).isEqualTo("Another");
        assertThat(another.path("visible").asBoolean()).isFalse();
        assertThat(another.path("flows").toString())
                .isEqualTo(("[{\"id\":%d,\"name\":\"Refunds\",\"visible\":false,\"settings\":[{\"environmentId\":2,"
                                + "\"audienceIds\":[\"team-a\"],\"enforcementMode\":\"ENFORCE\",\"monitoredByService\":false}],"
                                + "\"managers\":[\"asha Ode\",\"Ben Ito\",\"Cai Lum\"]}]")
                        .formatted(foreignFlow));
        JsonNode main = seen.json().path("projects").get(1);
        assertThat(main.path("visible").asBoolean()).isTrue();
        assertThat(names(main.path("flows"))).containsExactly("Booking");
        assertThat(main.path("flows").get(0).path("visible").asBoolean()).isTrue();
        assertThat(main.path("flows").get(0).path("managers")).isEmpty();
        assertThat(seen.text()).doesNotContain("Not published", "@", "Create booking");
        JsonNode complete = usage().path("projects").get(0).path("flows").get(0);
        assertThat(complete.path("visible").asBoolean()).isTrue();
        assertThat(complete.path("managers")).isEmpty();
    }

    @Test
    void whenFlowIsSwitchedOffSomewhere_thenOnlyTheOtherPlacesAreNamed() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        publish(version);
        // This audience has only ever had a version without the service.
        publish(finalizeNextVersion(flowId, BookingFlow.graph(createService("payments"))), STAGING, "team-a");
        publish(version, STAGING);
        assertThat(usage().toString())
                .contains(
                        "\"settings\":[{\"environmentId\":1,\"audienceIds\":[],\"enforcementMode\":\"MONITOR\",\"monitoredByService\":false},"
                                + "{\"environmentId\":2,\"audienceIds\":[],\"enforcementMode\":\"MONITOR\",\"monitoredByService\":false}]");

        switchOff(flowId);
        assertThat(usage().findValuesAsString("environmentId")).containsExactly("2");
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        assertThat(usage().path("projects").get(0).path("flows")).isEmpty();
    }

    @Test
    void whenOnlyEarlierVersionUsesService_thenItsFlowIsStillNamed() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(first);
        publish(finalizeNextVersion(
                first.json().path("flowId").asLong(), BookingFlow.graph(createService("payments"))));
        assertThat(names(usage().path("projects").get(0).path("flows"))).containsExactly("Booking");
    }

    private JsonNode usage() {
        return admin.get(SERVICES + "/" + serviceId + "/usage").json();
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

    private long createProjectWithManagers() {
        long project = createProject("Another");
        assign(serviceId, project);
        for (String name : List.of("Dev Rao", "asha Ode", "Ben Ito", "Cai Lum", "boss@guardian.test", "Gone Away")) {
            addToProject(project, createUser(name, "MEMBER"), "MANAGER");
        }
        addToProject(project, createUser("Aaron Editor", "MEMBER"), "EDITOR");
        jdbc.sql("update app_user set status = 'INACTIVE' where display_name = 'Gone Away'")
                .update();
        return project;
    }
}
