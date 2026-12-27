package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.COMPLETE;
import static io.github.prottayray.guardian.server.support.BookingFlow.INITIATE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class FlowBuilderTest extends FlowIntegrationTest {

    @Test
    void whenFlowSharesRequests_thenEveryStepOfEditingKeepsIt() {
        ApiClient.Response strict = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = strict.json().path("flowId").asLong();
        assertThat(strict.json().path("sharesRequests").asBoolean()).isFalse();
        ApiClient.Response sharing =
                finalizeNextVersion(flowId, BookingFlow.sharingRequests(BookingFlow.graph(serviceId)));
        assertThat(sharing.json().path("sharesRequests").asBoolean()).isTrue();

        JsonNode reopened =
                admin.get("/api/v1/editor-sessions/" + openFlow(flowId)).json();
        assertThat(reopened.path("graph").path("sharesRequests").asBoolean()).isTrue();
        JsonNode diff = admin.get("/api/v1/flows/" + flowId + "/versions/diff?from="
                        + strict.json().path("id").asLong() + "&to="
                        + sharing.json().path("id").asLong())
                .json();
        assertThat(diff.path("changedSettings").toString()).isEqualTo("[\"sharesRequests\"]");
    }

    @Test
    void whenGraphIsEdited_thenNothingIsWrittenToPostgres() {
        String session = openNewFlow("Booking");
        ApiClient.Response edited = putGraph(session, 0, BookingFlow.graph(serviceId));

        assertThat(edited.status()).isEqualTo(200);
        assertThat(edited.json().path("editRevision").asLong()).isEqualTo(1);
        assertThat(edited.json().path("flowId").isNull()).isTrue();
        assertThat(count("flow")).isZero();
        assertThat(count("flow_version")).isZero();
        assertThat(redis.getExpire("GUARDIAN:EDITOR:" + session)).isPositive();
    }

    @Test
    void whenDraftIsSavedAndReopened_thenGraphIsRestored() {
        String session = openNewFlow("Booking");
        FlowGraph graph = BookingFlow.graph(serviceId);
        JsonNode edited = putGraph(session, 0, graph).json().path("graph");
        long flowId = save(session, 1).json().path("flowId").asLong();

        JsonNode reopened = admin.get(session(openFlow(flowId))).json();

        assertThat(reopened.path("graph")).isEqualTo(edited);
        assertThat(reopened.path("stale").asBoolean()).isFalse();
    }

    @Test
    void whenWhitelistIsNullOrEmpty_thenTheDifferenceIsPreserved() {
        String session = openNewFlow("Booking");
        FlowGraph graph = BookingFlow.withStage(
                BookingFlow.graph(serviceId),
                INITIATE,
                stage -> new StageNode(
                        stage.stageKey(),
                        stage.serviceId(),
                        stage.name(),
                        stage.storagePolicy(),
                        stage.ttlMs(),
                        List.of(),
                        1.5,
                        2.5,
                        stage.identifier(),
                        stage.validator()));
        putGraph(session, 0, graph);
        JsonNode version = save(session, 1).json();

        JsonNode stages = admin.get("/api/v1/flows/" + version.path("flowId").asLong() + "/versions/"
                        + version.path("id").asLong())
                .json()
                .path("graph")
                .path("stages");

        assertThat(stages.get(0).path("contextWhitelist").isNull()).isTrue();
        assertThat(stages.get(1).path("contextWhitelist").isArray()).isTrue();
        assertThat(stages.get(1).path("positionY").asDouble()).isEqualTo(2.5);
    }

    @Test
    void whenDraftIsIncomplete_thenItCanBeSavedButNotFinalized() {
        String session = openNewFlow("Booking");
        FlowGraph graph = BookingFlow.graph(serviceId);
        putGraph(session, 0, new FlowGraph(true, false, graph.stages(), List.of()));

        assertThat(save(session, 1).status()).isEqualTo(200);
        ApiClient.Response finalized = finalizeVersion(session, 1);

        assertThat(finalized.status()).isEqualTo(422);
        assertThat(finalized.code()).isEqualTo("FLOW_INVALID");
        assertThat(finalized.json().path("errors").size()).isPositive();
        assertThat(finalized.json().path("errors").get(0).path("code").asString())
                .isNotBlank();
        assertThat(admin.get(session(session)).status()).isEqualTo(200);
    }

    @Test
    void whenStageIsRemoved_thenItsConnectorsAreDropped() {
        String session = openNewFlow("Booking");
        FlowGraph graph = BookingFlow.graph(serviceId);
        List<StageNode> remaining = graph.stages().stream()
                .filter(stage -> !stage.stageKey().equals(COMPLETE))
                .toList();

        JsonNode result = putGraph(session, 0, new FlowGraph(true, false, remaining, graph.connectors()))
                .json();

        assertThat(result.path("graph").path("connectors").size()).isEqualTo(3);
    }

    @Test
    void whenStageKeysAreDuplicated_thenGraphIsRejected() {
        FlowGraph graph = BookingFlow.graph(serviceId);
        List<StageNode> duplicated = new ArrayList<>(graph.stages());
        duplicated.add(graph.stages().get(0));

        assertThat(putGraph(openNewFlow("Booking"), 0, new FlowGraph(true, false, duplicated, null))
                        .status())
                .isEqualTo(400);
    }

    @Test
    void whenEditRevisionIsStale_thenEditIsRejected() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));

        assertThat(putGraph(session, 0, FlowGraph.empty()).code()).isEqualTo("STALE_EDIT");
        assertThat(save(session, 0).code()).isEqualTo("STALE_EDIT");
        assertThat(admin.get(session(session))
                        .json()
                        .path("graph")
                        .path("stages")
                        .size())
                .isEqualTo(5);
    }

    @Test
    void whenDraftIsSavedAgain_thenSameVersionIsUpdatedWithNewRevision() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));
        JsonNode first = save(session, 1).json();
        putGraph(
                session,
                1,
                BookingFlow.withStage(
                        BookingFlow.graph(serviceId), INITIATE, stage -> BookingFlow.withName(stage, "Renamed")));
        JsonNode second = save(session, 2).json();

        assertThat(second.path("id").asLong()).isEqualTo(first.path("id").asLong());
        assertThat(second.path("revision").asLong()).isEqualTo(1);
        assertThat(count("flow_version")).isEqualTo(1);
        assertThat(count("stage")).isEqualTo(5);
    }

    @Test
    void whenSaveIsRetriedAfterRedisMissedTheUpdate_thenNoDuplicateIsCreated() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));
        String key = "GUARDIAN:EDITOR:" + session;
        Object beforeSave = redis.opsForHash().get(key, "session");
        JsonNode first = save(session, 1).json();
        redis.opsForHash().put(key, "session", beforeSave);

        JsonNode retried = save(session, 1).json();
        redis.opsForHash().put(key, "session", beforeSave);
        putGraph(session, 1, BookingFlow.graph(serviceId));
        JsonNode continued = save(session, 2).json();

        assertThat(retried).isEqualTo(first);
        assertThat(continued.path("id").asLong()).isEqualTo(first.path("id").asLong());
        assertThat(count("flow")).isEqualTo(1);
        assertThat(count("flow_version")).isEqualTo(1);
    }

    // Until version 24 of the schema, every stage had a type.
    @Test
    void whenOpenSessionIsFromBeforeStagesLostTheirType_thenItOpensAndCanBeSaved() {
        String session = openNewFlow("Booking");
        JsonNode graph =
                putGraph(session, 0, BookingFlow.graph(serviceId)).json().path("graph");
        String key = "GUARDIAN:EDITOR:" + session;
        String stored = (String) redis.opsForHash().get(key, "session");
        String older = stored.replace("\"storagePolicy\":", "\"type\":\"API\",\"storagePolicy\":");
        assertThat(older.split("\"type\":\"API\"", -1))
                .hasSize(graph.path("stages").size() + 1);
        redis.opsForHash().put(key, "session", older);

        ApiClient.Response opened = admin.get(session(session));

        assertThat(opened.status()).as(opened.text()).isEqualTo(200);
        assertThat(opened.json().path("graph")).isEqualTo(graph);
        assertThat(admin.get("/api/v1/editor-sessions").json().path("items")).hasSize(1);
        assertThat(save(session, 1).status()).isEqualTo(200);
        assertThat(finalizeVersion(session, 1).status()).isEqualTo(200);
    }

    @Test
    void whenStageIsSentWithType_thenItIsRefusedAsEveryUnknownField() {
        String session = openNewFlow("Booking");
        Map<String, Object> stage = Map.of("stageKey", UUID.randomUUID(), "type", "API");

        ApiClient.Response refused = admin.put(
                session(session) + "/graph", Map.of("editRevision", 0, "graph", Map.of("stages", List.of(stage))));

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.text()).contains("type");
    }

    @Test
    void whenSameSessionIsSavedConcurrently_thenOneFlowIsCreated() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));

        List<Integer> statuses = Stream.generate(() ->
                        CompletableFuture.supplyAsync(() -> save(session, 1).status()))
                .limit(4)
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();

        assertThat(statuses).containsOnly(200);
        assertThat(count("flow")).isEqualTo(1);
        assertThat(count("flow_version")).isEqualTo(1);
    }

    @Test
    void whenAnotherSessionSavesTheDraft_thenOlderSessionIsStale() {
        String original = openNewFlow("Booking");
        putGraph(original, 0, BookingFlow.graph(serviceId));
        long flowId = save(original, 1).json().path("flowId").asLong();
        String first = openFlow(flowId);
        String second = openFlow(flowId);
        putGraph(first, 0, BookingFlow.graph(serviceId));
        putGraph(second, 0, FlowGraph.empty());

        assertThat(save(first, 1).status()).isEqualTo(200);

        assertThat(admin.get(session(second)).json().path("stale").asBoolean()).isTrue();
        assertThat(save(second, 1).code()).isEqualTo("STALE_EDIT");
        assertThat(count("stage")).isEqualTo(5);
    }

    @Test
    void whenTwoSessionsCloneTheSameVersionConcurrently_thenOnlyOneCreatesTheNextVersion() {
        long flowId = finalizeNewFlow("Booking", BookingFlow.graph(serviceId))
                .json()
                .path("flowId")
                .asLong();
        List<String> sessions = List.of(openFlow(flowId), openFlow(flowId));

        List<Integer> statuses = sessions.stream()
                .map(session ->
                        CompletableFuture.supplyAsync(() -> save(session, 0).status()))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(count("flow_version")).isEqualTo(2);
    }

    @Test
    void whenFinalizedVersionIsEdited_thenNewVersionKeepsStageKeys() {
        JsonNode first =
                finalizeNewFlow("Booking", BookingFlow.graph(serviceId)).json();
        long flowId = first.path("flowId").asLong();
        String session = openFlow(flowId);
        putGraph(
                session,
                0,
                BookingFlow.withStage(
                        BookingFlow.graph(serviceId), INITIATE, stage -> BookingFlow.withName(stage, "Renamed")));
        JsonNode second = save(session, 1).json();

        assertThat(second.path("version").asInt()).isEqualTo(2);
        assertThat(second.path("status").asString()).isEqualTo("DRAFT");
        assertThat(count("stage")).isEqualTo(10);
        assertThat(jdbc.sql("select count(distinct stage_key) from stage")
                        .query(Long.class)
                        .single())
                .isEqualTo(5);

        JsonNode diff = admin.get("/api/v1/flows/" + flowId + "/versions/diff?from="
                        + first.path("id").asLong() + "&to=" + second.path("id").asLong())
                .json();
        assertThat(diff.path("addedStages").size()).isZero();
        assertThat(diff.path("changedStages").size()).isEqualTo(1);
        assertThat(diff.path("changedStages").get(0).path("changedFields").toString())
                .isEqualTo("[\"name\"]");
        assertThat(diff.path("addedConnectors").size()).isZero();
    }

    @Test
    void whenDraftIsFinalized_thenItIsFinalizedInPlaceAndNotPublished() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));
        JsonNode draft = save(session, 1).json();
        JsonNode finalized = finalizeVersion(session, 1).json();

        assertThat(finalized.path("id").asLong()).isEqualTo(draft.path("id").asLong());
        assertThat(finalized.path("status").asString()).isEqualTo("FINALIZED");
        assertThat(admin.get("/api/v1/flows/" + draft.path("flowId").asLong())
                        .json()
                        .path("settings")
                        .isEmpty())
                .isTrue();
        assertThat(admin.get(session(session)).status()).isEqualTo(404);
    }

    @Test
    void whenVersionIsFinalized_thenItCannotBeDeletedOrOverwritten() {
        JsonNode version =
                finalizeNewFlow("Booking", BookingFlow.graph(serviceId)).json();
        String path = "/api/v1/flows/" + version.path("flowId").asLong() + "/versions/"
                + version.path("id").asLong();
        JsonNode before = admin.get(path).json();

        assertThat(admin.delete(path).code()).isEqualTo("VERSION_NOT_DRAFT");
        String session = openFlow(version.path("flowId").asLong());
        putGraph(session, 0, FlowGraph.empty());
        save(session, 1);

        assertThat(admin.get(path).json()).isEqualTo(before);
    }

    @Test
    void whenOnlyDraftIsDeleted_thenFlowIsDeleted() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));
        JsonNode draft = save(session, 1).json();

        assertThat(admin.delete("/api/v1/flows/" + draft.path("flowId").asLong() + "/versions/"
                                + draft.path("id").asLong())
                        .status())
                .isEqualTo(204);

        assertThat(count("flow")).isZero();
        assertThat(count("stage")).isZero();
        assertThat(save(session, 1).code()).isEqualTo("STALE_EDIT");
    }

    @Test
    void whenAnotherUserOpensTheSession_thenItIsNotFound() {
        String session = openNewFlow("Booking");

        assertThat(signedInAs("EDITOR").get(session(session)).status()).isEqualTo(404);
    }

    @Test
    void whenVersionIsPublishedAndRolledBack_thenSettingAndHistoryFollow() {
        ApiClient.Response first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = first.json().path("flowId").asLong();
        ApiClient.Response second = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));

        publish(first);
        publish(second);
        ApiClient.Response rolledBack = publish(first);
        publish(first);

        assertThat(rolledBack.json().path("settings").get(0).path("versionId").asLong())
                .isEqualTo(first.json().path("id").asLong());
        JsonNode history =
                admin.get("/api/v1/flows/" + flowId + "/publications").json().path("items");
        assertThat(history.size()).isEqualTo(3);
        assertThat(history.get(0).path("before").path("versionId").asLong())
                .isEqualTo(second.json().path("id").asLong());
        assertThat(history.get(2).path("before").isNull()).isTrue();
    }

    @Test
    void whenDraftIsPublished_thenItIsRejected() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));

        assertThat(publish(save(session, 1)).code()).isEqualTo("VERSION_NOT_FINALIZED");
    }

    @Test
    void whenServiceIsUsedByPublishedFlow_thenItCannotBeDeactivated() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version);
        String service = "/api/v1/services/" + serviceId;
        long flowId = version.json().path("flowId").asLong();

        assertThat(admin.patch(service, Map.of("status", "INACTIVE")).code()).isEqualTo("SERVICE_IN_USE");

        switchOff(flowId);
        assertThat(admin.patch(service, Map.of("status", "INACTIVE")).status()).isEqualTo(200);
        assertThat(change(flowId, setting(flowId, DEVELOPMENT), Map.of("enabled", true))
                        .code())
                .isEqualTo("FLOW_INVALID");
    }

    @Test
    void whenServiceIsInactive_thenFinalizedVersionCannotBePublished() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE"));

        assertThat(publish(version).code()).isEqualTo("FLOW_INVALID");
    }

    @Test
    void whenSessionIsUnknown_thenItIsNotFound() {
        assertThat(admin.get(session(UUID.randomUUID().toString())).status()).isEqualTo(404);
        assertThat(admin.get(session("not-a-uuid")).status()).isEqualTo(400);
    }
}
