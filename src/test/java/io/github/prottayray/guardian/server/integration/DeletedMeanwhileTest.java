package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.graph;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Somebody deletes something between two queries of the same request.
class DeletedMeanwhileTest extends FlowIntegrationTest {

    private long projectId;

    @BeforeEach
    void createSecondProject() {
        projectId = createProject("Second");
    }

    @Test
    void whenProjectIsDeletedWhileProjectsAreListed_thenListIsFromBefore() {
        ApiClient.Response listed = readWhileDeleting("flow", () -> admin.get("/api/v1/projects"));

        assertThat(listed.status()).isEqualTo(200);
        assertThat(listed.json().path("items")).hasSize(2);
        assertThat(admin.get("/api/v1/projects").json().path("items")).hasSize(1);
    }

    @Test
    void whenProjectOfFlowIsDeletedWhileTokensAreListed_thenListIsFromBefore() {
        long flowId = flowId(finalizeInSecondProject("Booking"));
        createToken(admin, Map.of("flowIds", List.of(flowId)));

        ApiClient.Response listed = readWhileDeleting("project", () -> admin.get("/api/v1/agent-tokens"));

        assertThat(listed.status()).as(listed.text()).isEqualTo(200);
        assertThat(listed.text()).contains("Second");
    }

    @Test
    void whenProjectOfOtherFlowIsDeletedDuringCheck_thenWarningIsFromBefore() {
        publish(finalizeNewFlow("Planned", graph(serviceId)));
        publish(finalizeInSecondProject("Other"));

        ApiClient.Response checked = readWhileDeleting(
                "project",
                () -> admin.get(
                        "/api/v1/flows/1/environments/1/publication-check?versionId=1&enforcementMode=ENFORCE"));

        assertThat(checked.status()).as(checked.text()).isEqualTo(200);
        assertThat(checked.text()).contains("of the project \\\"Second\\\"");
    }

    private ApiClient.Response finalizeInSecondProject(String name) {
        assign(serviceId, projectId);
        ApiClient.Response version = finalizeNewFlow(name, graph(serviceId));
        assertThat(admin.patch("/api/v1/flows/" + flowId(version), Map.of("projectId", projectId))
                        .status())
                .isEqualTo(200);
        return version;
    }

    private static long flowId(ApiClient.Response version) {
        return version.json().path("flowId").asLong();
    }

    // The request has to wait for the table, and goes on when the project is gone.
    private ApiClient.Response readWhileDeleting(String table, Supplier<ApiClient.Response> request) {
        return inOneMoment()
                .send("lock table " + table, this::deleteSecondProject, List.of(request))
                .get(0);
    }

    private void deleteSecondProject() {
        jdbc.sql("update flow set project_id = ? where project_id = ?")
                .params(MAIN, projectId)
                .update();
        jdbc.sql("delete from project where id = ?").param(projectId).update();
    }
}
