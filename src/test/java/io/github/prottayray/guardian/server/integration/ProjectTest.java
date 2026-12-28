package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.LongStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ProjectTest extends FlowIntegrationTest {

    private static final String PROJECTS = "/api/v1/projects";
    private static final Duration MOVED_BACK = Duration.ofMinutes(1);

    @Test
    void whenManagerCreatesProject_thenTheyManageItAndOthersDoNotSeeIt() {
        ApiClient manager = signedInAs("MANAGER");

        ApiClient.Response created = manager.post(PROJECTS, Map.of("name", "Payments", "description", "Money"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.json().path("accessLevel").asString()).isEqualTo("MANAGER");
        assertThat(names(manager)).containsExactly("Main", "Payments");
        assertThat(names(signedInAs("VIEWER"))).containsExactly("Main");
        assertThat(names(admin)).containsExactly("Main", "Payments");
        assertThat(names(signedInAs("MEMBER"))).isEmpty();
    }

    @Test
    void whenProjectsAreListed_thenTheyHaveCountsAndLastActivity() {
        createProject("Payments");
        signedInAs("EDITOR");
        JsonNode empty = project("Payments");
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        JsonNode before = project("Main");
        moveChangesBack();
        publish(version);

        JsonNode after = project("Main");
        assertThat(after.path("flowCount").asInt()).isEqualTo(1);
        assertThat(after.path("serviceCount").asInt()).isEqualTo(1);
        assertThat(after.path("memberCount").asInt()).isEqualTo(1);
        assertThat(lastActivity(before))
                .isEqualTo(version.json().path("modifiedAt").asString());
        assertThat(Instant.parse(lastActivity(after)))
                .isAfter(Instant.parse(lastActivity(before)).minus(MOVED_BACK));
        assertThat(empty.path("flowCount").asInt()).isZero();
        assertThat(lastActivity(empty)).isEqualTo(empty.path("modifiedAt").asString());
    }

    @Test
    void whenCallerManagesNoProject_thenTheyCannotCreateOne() {
        ApiClient.Response rejected = signedInAs("EDITOR").post(PROJECTS, Map.of("name", "Payments"));

        assertThat(rejected.status()).isEqualTo(403);
        assertThat(rejected.json().path("requiredLevel").asString()).isEqualTo("MANAGER");
    }

    @Test
    void whenProjectNameIsTaken_thenItIsRejectedIgnoringCase() {
        long id = createProject("Payments");

        assertThat(admin.post(PROJECTS, Map.of("name", "main")).code()).isEqualTo("CONFLICT");
        assertThat(admin.patch(PROJECTS + "/" + id, Map.of("name", "MAIN")).code())
                .isEqualTo("CONFLICT");
        assertThat(admin.patch(PROJECTS + "/" + MAIN, Map.of("name", "Bookings"))
                        .status())
                .isEqualTo(200);
    }

    @Test
    void whenProjectHasFlowsOrIsTheLast_thenItCannotBeDeleted() {
        assertThat(admin.delete(PROJECTS + "/" + MAIN).code()).isEqualTo("LAST_PROJECT");

        long other = createProject("Payments");
        save(openNewFlow("Booking"), 0);
        assertThat(admin.delete(PROJECTS + "/" + MAIN).code()).isEqualTo("PROJECT_IN_USE");
        assertThat(admin.delete(PROJECTS + "/" + other).status()).isEqualTo(204);
    }

    @Test
    void whenAllProjectsAreDeletedAtOnce_thenOneStays() {
        createProject("Payments");
        createProject("Refunds");

        List<CompletableFuture<ApiClient.Response>> requests = LongStream.rangeClosed(1, 3)
                .mapToObj(id -> CompletableFuture.supplyAsync(() -> admin.delete(PROJECTS + "/" + id)))
                .toList();

        assertThat(requests.stream().map(request -> request.join().status())).containsExactlyInAnyOrder(204, 204, 409);
        assertThat(count("project")).isEqualTo(1);
    }

    @Test
    void whenServiceIsNotAssigned_thenFlowCannotUseIt() {
        long unassigned = createUnassignedService("payments");
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(unassigned));

        assertThat(save(session, 1).status()).isEqualTo(200);
        ApiClient.Response rejected = finalizeVersion(session, 1);

        assertThat(rejected.code()).isEqualTo("FLOW_INVALID");
        assertThat(rejected.json().path("errors").get(0).path("code").asString())
                .isEqualTo("SERVICE_NOT_IN_PROJECT");
        assertThat(serviceNames("?projectId=" + MAIN)).containsExactly("booking");
        assertThat(serviceNames("")).containsExactly("booking", "payments");
    }

    @Test
    void whenFlowIsOnWithService_thenServiceCannotLeaveTheProject() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        publish(version);
        String assignment = PROJECTS + "/" + MAIN + "/services/" + serviceId;

        ApiClient.Response rejected = admin.delete(assignment);
        assertThat(rejected.code()).isEqualTo("SERVICE_IN_USE");
        assertThat(rejected.json().path("flowCount").asInt()).isEqualTo(1);

        switchOff(flowId);
        assertThat(admin.delete(assignment).status()).isEqualTo(204);
        assertThat(change(flowId, setting(flowId, DEVELOPMENT), Map.of("enabled", true))
                        .code())
                .isEqualTo("FLOW_INVALID");
    }

    @Test
    void whenFlowMoves_thenItsServicesMustBeAssignedThere() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version);
        String flow = "/api/v1/flows/" + version.json().path("flowId").asLong();
        long target = createProject("Payments");

        ApiClient.Response rejected = admin.patch(flow, Map.of("projectId", target));
        assertThat(rejected.code()).isEqualTo("SERVICE_NOT_IN_PROJECT");
        assertThat(rejected.json().path("services").toString()).isEqualTo("[\"booking\"]");

        assign(serviceId, target);
        ApiClient.Response moved = admin.patch(flow, Map.of("projectId", target));
        assertThat(moved.json().path("project").path("name").asString()).isEqualTo("Payments");
    }

    @Test
    void whenFlowMoves_thenAccessFollowsTheNewProjectAndTheFlow() {
        long flowId = save(openNewFlow("Booking"), 0).json().path("flowId").asLong();
        String flow = "/api/v1/flows/" + flowId;
        String session = openFlow(flowId);
        ApiClient manager = signedInAs("MANAGER");
        ApiClient viewer = signedInAs("VIEWER");
        ApiClient shared = signedInAs("MEMBER");
        long sharedId = shared.get("/api/v1/auth/me").json().path("id").asLong();
        admin.put(flow + "/members/" + sharedId, Map.of("accessLevel", "MANAGER"));
        long foreign = createProject("Payments");
        long own = manager.post(PROJECTS, Map.of("name", "Refunds"))
                .json()
                .path("id")
                .asLong();

        assertThat(manager.patch(flow, Map.of("projectId", foreign)).status()).isEqualTo(404);
        assertThat(shared.patch(flow, Map.of("projectId", own)).status()).isEqualTo(403);
        assertThat(manager.patch(flow, Map.of("projectId", own)).status()).isEqualTo(200);

        assertThat(viewer.get(flow).status()).isEqualTo(404);
        assertThat(shared.get(flow).status()).isEqualTo(200);
        assertThat(admin.get(session(session)).json().path("projectId").asLong())
                .isEqualTo(own);
    }

    private JsonNode project(String name) {
        return StreamSupport.stream(admin.get(PROJECTS).json().path("items").spliterator(), false)
                .filter(project -> name.equals(project.path("name").asString()))
                .findFirst()
                .orElseThrow();
    }

    // A change has the time of the server, and a publication the one of PostgreSQL, which can be behind.
    private void moveChangesBack() {
        for (String table : List.of("project", "flow", "flow_version")) {
            // Without the trigger that protects finalized versions.
            jdbc.sql("do $$ begin set local session_replication_role = replica; update " + table
                            + " set modified_at = modified_at - interval '" + MOVED_BACK + "'; end $$")
                    .update();
        }
    }

    private static String lastActivity(JsonNode project) {
        return project.path("lastActivityAt").asString();
    }

    private List<String> names(ApiClient client) {
        return StreamSupport.stream(client.get(PROJECTS).json().path("items").spliterator(), false)
                .map(project -> project.path("name").asString())
                .toList();
    }

    private List<String> serviceNames(String query) {
        JsonNode items = admin.get("/api/v1/services" + query).json().path("items");
        return StreamSupport.stream(items.spliterator(), false)
                .map(service -> service.path("name").asString())
                .toList();
    }
}
