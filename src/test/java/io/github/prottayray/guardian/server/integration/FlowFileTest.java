package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class FlowFileTest extends FlowIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    // flow-file-example.json is the example in docs/flow-file.md of guardian-java-sdk.
    @Test
    void whenExampleOfTheSdkIsExported_thenFileHasTheSameFieldsInTheSameOrder() {
        JsonNode example = readExample();
        FlowGraph graph = toGraph(example);
        long flowId = finalizeNewFlow("Booking", graph).json().path("flowId").asLong();
        finalizeNextVersion(flowId, graph);
        ApiClient.Response third = finalizeNextVersion(flowId, graph);

        ApiClient.Response file = export(third);

        assertThat(file.status()).isEqualTo(200);
        assertThat(file.headers().firstValue("Content-Type")).hasValue("application/json");
        assertThat(file.headers().firstValue("Content-Disposition")).hasValue("attachment; filename=\"booking.json\"");
        // As text, because the order of the fields counts.
        assertThat(file.json().toString()).isEqualTo(example.toString());
        assertThat(file.text())
                .startsWith("{\n  \"formatVersion\": 1,\n  \"name\": \"Booking\",\n")
                .contains("      \"contextWhitelist\": [\n        \"bookingId\",\n        \"price\"\n      ],\n")
                .endsWith("  ]\n}\n")
                .doesNotContain("null", "position", "serviceId", "\r");
    }

    @Test
    void whenStagesAreSavedInAnotherOrder_thenOnlyVersionChangesInFile() {
        FlowGraph graph =
                BookingFlow.withConnector(BookingFlow.graph(serviceId), BookingFlow.CREATE, BookingFlow.COMPLETE);
        ApiClient.Response first = finalizeNewFlow("Hôtel / Booking", graph);
        List<StageNode> stages = new ArrayList<>(graph.stages());
        List<Connector> connectors = new ArrayList<>(graph.connectors());
        Collections.reverse(stages);
        Collections.reverse(connectors);
        ApiClient.Response second = finalizeNextVersion(
                first.json().path("flowId").asLong(), new FlowGraph(true, false, stages, connectors));

        ApiClient.Response file = export(first);

        assertThat(export(first).text()).isEqualTo(file.text());
        assertThat(export(second).text()).isEqualTo(file.text().replace("\"version\": 1,", "\"version\": 2,"));
        assertThat(file.headers().firstValue("Content-Disposition").orElseThrow())
                .contains("hotel-booking.json");
        assertThat(file.json().path("stages").get(0).path("name").asString()).isEqualTo("Create booking");
        assertThat(file.json().path("connectors").get(0).path("toStageKey").asString())
                .isEqualTo(BookingFlow.INITIATE.toString());
    }

    @Test
    void whenValuesAreMissing_thenOnlyThoseWithMeaningAreWritten() {
        FlowGraph graph = BookingFlow.withStage(
                BookingFlow.graph(serviceId), BookingFlow.CREATE, FlowFileTest::withEmptyWhitelist);
        graph = BookingFlow.withStage(
                graph, BookingFlow.COMPLETE, stage -> BookingFlow.withValidator(stage, ValidatorSpec.DEFAULT));

        ApiClient.Response file = export(finalizeNewFlow("Booking", graph));

        JsonNode create = file.json().path("stages").get(0);
        assertThat(file.text()).contains("\"contextWhitelist\": [],\n");
        assertThat(create.path("contextWhitelist").isArray()).isTrue();
        assertThat(file.json().path("stages").get(1).has("contextWhitelist")).isFalse();
        assertThat(file.json().path("stages").get(4).has("validator")).isFalse();
    }

    @Test
    void whenVersionSharesRequests_thenFileSaysSo() {
        FlowGraph graph = BookingFlow.sharingRequests(BookingFlow.graph(serviceId));

        assertThat(export(finalizeNewFlow("Booking", graph)).text())
                .contains("  \"contextPropagationEnabled\": true,\n  \"sharesRequests\": true,\n");
    }

    @Test
    void whenVersionIsDraft_thenItIsNotExported() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));

        ApiClient.Response refused = export(save(session, 1));

        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.code()).isEqualTo("VERSION_NOT_FINALIZED");
    }

    @Test
    void whenOldVersionHasEqualNames_thenItWorksButIsNotExported() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        jdbc.sql("alter table stage disable trigger user").update();
        jdbc.sql("update stage set name = 'create Booking ' where name = 'Verify payment'")
                .update();
        jdbc.sql("alter table stage enable trigger user").update();

        ApiClient.Response refused = export(version);

        assertThat(publish(version).status()).isEqualTo(201);
        assertThat(refused.status()).isEqualTo(422);
        assertThat(refused.code()).isEqualTo("FLOW_INVALID");
        assertThat(refused.json().path("detail").asString()).contains("Rename one in a new version");
        assertThat(refused.json().path("errors").size()).isEqualTo(2);
        assertThat(refused.json().path("errors").get(0).path("code").asString()).isEqualTo("DUPLICATE_NAME");
    }

    private ApiClient.Response export(ApiClient.Response version) {
        return admin.get("/api/v1/flows/" + version.json().path("flowId").asLong() + "/versions/"
                + version.json().path("id").asLong() + "/file");
    }

    private static StageNode withEmptyWhitelist(StageNode stage) {
        return new StageNode(
                stage.stageKey(),
                stage.serviceId(),
                stage.name(),
                null,
                StoragePolicy.CLIENT,
                stage.ttlMs(),
                List.of(),
                null,
                null,
                stage.identifier(),
                null);
    }

    private FlowGraph toGraph(JsonNode file) {
        Map<String, Long> services = Map.of(
                "booking-service", createService("booking-service"),
                "payment-service", createService("payment-service"));
        ObjectNode graph = (ObjectNode) file.deepCopy();
        graph.remove(List.of("formatVersion", "name", "version"));
        graph.path("stages").forEach(stage -> {
            String service = ((ObjectNode) stage).remove("service").stringValue();
            ((ObjectNode) stage).put("serviceId", services.get(service));
        });
        return JSON.treeToValue(graph, FlowGraph.class);
    }

    private static JsonNode readExample() {
        InputStream file = FlowFileTest.class.getResourceAsStream("/flow-file-example.json");
        return JSON.readTree(file);
    }
}
