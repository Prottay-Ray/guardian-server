package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.INITIATE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ConfigurationPullTest extends FlowIntegrationTest {

    private SdkClient sdk;

    @BeforeEach
    void issueCredential() {
        sdk = sdkFor(serviceId);
    }

    @Test
    void whenFlowIsPublished_thenCompleteGraphIsDelivered() {
        long payments = createService("payments");
        FlowGraph graph =
                BookingFlow.withStage(BookingFlow.graph(payments), CREATE, stage -> onService(stage, serviceId));
        String versionId = publishNew("Booking", graph);

        JsonNode settings = sdk.pull(null).json();
        JsonNode flow = settings.path("flows").get(0);
        JsonNode page = sdk.load(versionId).json();
        JsonNode item = page.path("items").get(0);

        assertThat(settings.path("contractVersion").asString()).isEqualTo("1");
        assertThat(flow.path("publishedVersionId").asString()).isEqualTo(versionId);
        assertThat(versionIds(settings)).containsExactly(versionId);
        assertThat(item.path("flowVersionId").asString()).isEqualTo(versionId);
        assertThat(item.path("flowId")).isEqualTo(flow.path("id"));
        assertThat(item.path("stages").size()).isEqualTo(5);
        assertThat(item.path("requires").isEmpty()).isTrue();
        assertThat(item.path("connectors").get(0).toString())
                .isEqualTo("{\"fromStageKey\":\"%s\",\"toStageKey\":\"%s\"}".formatted(CREATE, INITIATE));
        assertThat(item.path("stages").get(0).path("serviceName").asString()).isEqualTo("booking");
        assertThat(item.path("stages").get(1).path("serviceName").asString()).isEqualTo("payments");
        assertThat(item.path("stages")
                        .get(1)
                        .path("validator")
                        .path("repeatMax")
                        .asInt())
                .isEqualTo(1);
        assertThat(page.toString()).doesNotContain("iphertext");
    }

    @Test
    void whenVersionWasNeverPublished_thenItIsNotDelivered() {
        ApiClient.Response finalized = finalizeNewFlow("Finalized", BookingFlow.graph(serviceId));
        String draft = openNewFlow("Draft");
        putGraph(draft, 0, BookingFlow.graph(serviceId));
        save(draft, 1);

        assertNothingIsDelivered(randomId(finalized));
    }

    @Test
    void whenFlowDoesNotInvolveService_thenItIsNotDelivered() {
        assertNothingIsDelivered(publishNew("Payments", BookingFlow.graph(createService("payments"))));
    }

    @Test
    void whenVersionIsSuperseded_thenItIsStillDelivered() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(first);
        ApiClient.Response second =
                finalizeNextVersion(first.json().path("flowId").asLong(), BookingFlow.graph(serviceId));
        publish(second);

        JsonNode settings = sdk.pull(null).json();

        String firstId = randomId(first);
        String secondId = randomId(second);
        assertThat(settings.path("flows").get(0).path("publishedVersionId").asString())
                .isEqualTo(secondId);
        assertThat(versionIds(settings)).containsExactly(secondId, firstId);
        assertThat(sdk.load(firstId, secondId).json().path("items").size()).isEqualTo(2);
    }

    @Test
    void whenServiceIsNoLongerInTheFlow_thenItStillReceivesTheVersionItWasIn() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(first);
        ApiClient.Response second =
                finalizeNextVersion(first.json().path("flowId").asLong(), BookingFlow.graph(createService("payments")));
        publish(second);

        JsonNode settings = sdk.pull(null).json();

        assertThat(settings.path("flows").get(0).path("publishedVersionId"))
                .isEqualTo(second.json().path("randomId"));
        assertThat(versionIds(settings)).containsExactly(randomId(first));
    }

    @Test
    void whenSnapshotIsUnchanged_thenNotModifiedIsReturned() {
        String versionId = publishNew("Booking", BookingFlow.graph(serviceId));
        ApiClient.Response first = sdk.pull(null);
        String etag = first.headers().firstValue("ETag").orElseThrow();
        Map<String, String> condition = Map.of("If-None-Match", etag);

        assertThat(etag).isEqualTo("\"" + first.json().path("snapshotId").asString() + "\"");
        assertThat(sdk.pull(null, condition).status()).isEqualTo(304);

        long flowId = jdbc.sql("select flow_id from flow_version where random_id = ?::uuid")
                .param(versionId)
                .query(Long.class)
                .single();
        switchOff(flowId);
        ApiClient.Response changed = sdk.pull(null, condition);
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.json().path("flows").get(0).path("enabled").asBoolean())
                .isFalse();
    }

    @Test
    void whenVersionIdsAreMissingOrTooMany_thenRequestIsRejected() {
        assertThat(sdk.load().status()).isEqualTo(400);
        assertThat(sdk.load("abc").status()).isEqualTo(400);
        assertThat(sdk.load(1).status()).isEqualTo(400);
        assertThat(sdk.load(randomIds(101)).status()).isEqualTo(400);
        assertThat(sdk.load(randomIds(100)).status()).isEqualTo(200);
    }

    // A backup can have an earlier state of a draft, which is then finalized a second time with another content.
    @Test
    void whenVersionIsFinalized_thenItGetsAnIdThatNoDraftHad() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));
        ApiClient.Response draft = save(session, 1);
        String idOfDraft = jdbc.sql("select random_id::text from flow_version")
                .query(String.class)
                .single();
        String id = randomId(finalizeVersion(session, 1));

        assertThat(draft.json().path("randomId").isNull()).isTrue();
        assertThat(id).isNotEqualTo(idOfDraft);
        assertThat(jdbc.sql("select random_id::text from flow_version")
                        .query(String.class)
                        .single())
                .isEqualTo(id);
    }

    @Test
    void whenVersionSharesRequests_thenItIsDeliveredWithTheProject() {
        FlowGraph graph = BookingFlow.graph(serviceId);
        String strict = publishNew("Strict", graph);
        String sharing = publishNew("Sharing", BookingFlow.sharingRequests(graph));

        JsonNode flows = sdk.pull(null).json().path("flows");
        JsonNode items = sdk.load(strict, sharing).json().path("items");

        long projectId =
                jdbc.sql("select min(id) from project").query(Long.class).single();
        assertThat(flows).allMatch(flow -> flow.path("projectId").asLong() == projectId);
        assertThat(items)
                .hasSize(2)
                .allMatch(item -> item.path("sharesRequests").asBoolean()
                        == item.path("flowVersionId").asString().equals(sharing));
    }

    private static Object[] randomIds(int count) {
        return Stream.generate(UUID::randomUUID).limit(count).toArray();
    }

    private void assertNothingIsDelivered(String versionId) {
        assertThat(sdk.pull(null).json().path("flows").size()).isZero();
        assertThat(sdk.load(versionId).json().path("items").size()).isZero();
    }

    private String publishNew(String name, FlowGraph graph) {
        ApiClient.Response version = finalizeNewFlow(name, graph);
        assertThat(publish(version).status()).isEqualTo(201);
        return randomId(version);
    }

    private SdkClient sdkFor(long id) {
        return new SdkClient(anonymous(), admin.post("/api/v1/services/" + id + "/credentials", IN_DEVELOPMENT));
    }

    private static StageNode onService(StageNode stage, long id) {
        return new StageNode(
                stage.stageKey(),
                id,
                stage.name(),
                stage.type(),
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                stage.validator());
    }
}
