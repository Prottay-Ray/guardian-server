package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

class FlowListTest extends FlowIntegrationTest {

    private static final String FLOWS = "/api/v1/flows";

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void whenFlowHasNewerDraft_thenPublishedAndNewestVersionsDiffer() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(first);
        long flowId = first.json().path("flowId").asLong();
        long draftId = save(openFlow(flowId), 0).json().path("id").asLong();

        JsonNode flow = admin.get(FLOWS).json().path("items").get(0);

        assertThat(flow.path("settings").get(0).path("version").asInt()).isEqualTo(1);
        assertThat(flow.path("newestVersion").path("id").asLong()).isEqualTo(draftId);
        assertThat(flow.path("newestVersion").path("version").asInt()).isEqualTo(2);
        assertThat(flow.path("newestVersion").path("status").asString()).isEqualTo("DRAFT");
        // Only the list says whether the flow works.
        assertThat(((ObjectNode) flow).without("health"))
                .isEqualTo(admin.get(FLOWS + "/" + flowId).json());
    }

    @Test
    void whenFlowIsNotPublished_thenItHasNoSettings() {
        save(openNewFlow("Booking"), 0);

        JsonNode flow = admin.get(FLOWS).json().path("items").get(0);

        assertThat(flow.path("settings").isEmpty()).isTrue();
        assertThat(flow.path("newestVersion").path("version").asInt()).isEqualTo(1);
    }

    @Test
    void whenFlowIsPublishedOrUpdated_thenResponseHasVersionDetails() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));

        JsonNode published = publish(version).json();
        JsonNode renamed = admin.patch(
                        FLOWS + "/" + version.json().path("flowId").asLong(), Map.of("name", "Renamed"))
                .json();

        for (JsonNode flow : List.of(published, renamed)) {
            assertThat(flow.path("settings").get(0).path("version").asInt()).isEqualTo(1);
            assertThat(flow.path("newestVersion").path("status").asString()).isEqualTo("FINALIZED");
        }
    }

    @Test
    void whenListsGrow_thenQueryCountStaysTheSame() {
        long flowId = createFlowWithSession(0);
        List<String> lists = List.of(FLOWS, FLOWS + "/" + flowId + "/versions", "/api/v1/editor-sessions");
        List<Long> before = lists.stream().map(this::countStatements).toList();

        IntStream.rangeClosed(1, 4).forEach(this::createFlowWithSession);

        assertThat(lists.stream().map(this::countStatements)).isEqualTo(before);
        assertThat(admin.get(FLOWS).json().path("items").size()).isEqualTo(5);
        assertThat(admin.get("/api/v1/editor-sessions").json().path("items").size())
                .isEqualTo(5);
    }

    private long createFlowWithSession(int number) {
        ApiClient.Response version = finalizeNewFlow("Flow " + number, BookingFlow.graph(serviceId));
        publish(version);
        long flowId = version.json().path("flowId").asLong();
        openFlow(flowId);
        return flowId;
    }

    private long countStatements(String path) {
        Statistics statistics =
                entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        admin.get(path);
        long statements = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        assertThat(statements).isPositive();
        return statements;
    }
}
