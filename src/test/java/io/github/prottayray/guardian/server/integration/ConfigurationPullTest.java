package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
        long versionId = publishNew("Booking", graph);

        JsonNode page = sdk.pull(null).json();
        JsonNode item = page.path("items").get(0);

        assertThat(page.path("contractVersion").asString()).isEqualTo("1");
        assertThat(item.path("flowVersionId").asLong()).isEqualTo(versionId);
        assertThat(item.path("flow").path("publishedVersionId").asLong()).isEqualTo(versionId);
        assertThat(item.path("stages").size()).isEqualTo(5);
        assertThat(item.path("connectors").size()).isEqualTo(4);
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
        finalizeNewFlow("Finalized", BookingFlow.graph(serviceId));
        String draft = openNewFlow("Draft");
        putGraph(draft, 0, BookingFlow.graph(serviceId));
        save(draft, 1);

        assertThat(sdk.pull(null).json().path("items").size()).isZero();
    }

    @Test
    void whenFlowDoesNotInvolveService_thenItIsNotDelivered() {
        publishNew("Payments", BookingFlow.graph(createService("payments")));

        assertThat(sdk.pull(null).json().path("items").size()).isZero();
    }

    @Test
    void whenVersionIsSuperseded_thenItIsStillDelivered() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(first);
        ApiClient.Response second =
                finalizeNextVersion(first.json().path("flowId").asLong(), BookingFlow.graph(serviceId));
        publish(second);

        JsonNode items = sdk.pull(null).json().path("items");

        assertThat(items.size()).isEqualTo(2);
        for (JsonNode item : items) {
            assertThat(item.path("flow").path("publishedVersionId").asLong())
                    .isEqualTo(second.json().path("id").asLong());
        }
    }

    @Test
    void whenResultsSpanPages_thenCursorReturnsEveryVersionOnce() {
        List<Long> published = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            published.add(publishNew("Flow " + index, BookingFlow.graph(serviceId)));
        }

        List<Long> pulled = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            JsonNode page = sdk.pull("limit=2" + (cursor == null ? "" : "&cursor=" + cursor))
                    .json();
            page.path("items")
                    .forEach(item -> pulled.add(item.path("flowVersionId").asLong()));
            cursor = page.path("nextCursor").isNull()
                    ? null
                    : page.path("nextCursor").asString();
            pages++;
        } while (cursor != null && pages < 10);

        assertThat(pulled).isEqualTo(published);
        assertThat(pages).isEqualTo(3);
    }

    @Test
    void whenPublicationHappensMidPull_thenCursorIsRejected() {
        publishNew("First", BookingFlow.graph(serviceId));
        publishNew("Second", BookingFlow.graph(serviceId));
        String cursor = sdk.pull("limit=1").json().path("nextCursor").asString();

        publishNew("Third", BookingFlow.graph(serviceId));

        assertThat(sdk.pull("limit=1&cursor=" + cursor).code()).isEqualTo("SNAPSHOT_CHANGED");
    }

    @Test
    void whenSnapshotIsUnchanged_thenNotModifiedIsReturned() {
        long flowVersionId = publishNew("Booking", BookingFlow.graph(serviceId));
        ApiClient.Response first = sdk.pull(null);
        String etag = first.headers().firstValue("ETag").orElseThrow();
        Map<String, String> condition = Map.of("If-None-Match", etag);

        assertThat(etag).isEqualTo("\"" + first.json().path("snapshotId").asString() + "\"");
        assertThat(sdk.pull(null, condition).status()).isEqualTo(304);

        long flowId = jdbc.sql("select flow_id from flow_version where id = ?")
                .param(flowVersionId)
                .query(Long.class)
                .single();
        admin.patch("/api/v1/flows/" + flowId, Map.of("status", "INACTIVE"));
        ApiClient.Response changed = sdk.pull(null, condition);
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.json()
                        .path("items")
                        .get(0)
                        .path("flow")
                        .path("status")
                        .asString())
                .isEqualTo("INACTIVE");
    }

    @Test
    void whenCursorIsMalformed_thenItIsRejected() {
        assertThat(sdk.pull("cursor=abc").code()).isEqualTo("INVALID_CURSOR");
        assertThat(sdk.pull("limit=101").status()).isEqualTo(400);
    }

    private long publishNew(String name, FlowGraph graph) {
        ApiClient.Response version = finalizeNewFlow(name, graph);
        assertThat(publish(version).status()).isEqualTo(200);
        return version.json().path("id").asLong();
    }

    private SdkClient sdkFor(long id) {
        return new SdkClient(anonymous(), admin.post("/api/v1/services/" + id + "/credentials", null));
    }

    private static StageNode onService(StageNode stage, long id) {
        return new StageNode(
                stage.stageKey(),
                id,
                stage.name(),
                stage.type(),
                stage.contextStoragePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                stage.validator());
    }
}
