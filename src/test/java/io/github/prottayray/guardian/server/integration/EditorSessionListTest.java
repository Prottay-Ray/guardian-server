package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class EditorSessionListTest extends FlowIntegrationTest {

    private static final String SESSIONS = "/api/v1/editor-sessions";

    private String index;

    @BeforeEach
    void findIndex() {
        index = "GUARDIAN:EDITOR_SESSIONS:"
                + admin.get("/api/v1/auth/me").json().path("id").asLong();
    }

    @Test
    void whenSessionIsOpened_thenItIsListedWithoutItsGraph() {
        String id = openNewFlow("Booking");

        JsonNode items = admin.get(SESSIONS).json().path("items");

        assertThat(items.size()).isEqualTo(1);
        JsonNode session = items.get(0);
        assertThat(session.propertyNames())
                .containsExactlyInAnyOrder(
                        "id",
                        "flowId",
                        "flowName",
                        "baseVersionId",
                        "stale",
                        "hasUnsavedChanges",
                        "createdAt",
                        "expiresAt");
        assertThat(session.path("id").asString()).isEqualTo(id);
        assertThat(session.path("flowName").asString()).isEqualTo("Booking");
        assertThat(session.path("flowId").isNull()).isTrue();
        assertThat(session.path("baseVersionId").isNull()).isTrue();
        assertThat(session.path("stale").asBoolean()).isFalse();
    }

    @Test
    void whenAnotherUserHasSessions_thenTheyAreNotListed() {
        openNewFlow("Booking");
        ApiClient editor = signedInAs("EDITOR");

        assertThat(editor.get(SESSIONS).json().path("items").size()).isZero();
        assertThat(signedInAs("VIEWER").get(SESSIONS).json().path("items").size())
                .isZero();
        assertThat(anonymous().get(SESSIONS).status()).isEqualTo(401);
    }

    @Test
    void whenSessionIsChanged_thenItMovesToTheTopAndIsExtended() {
        String first = openNewFlow("First");
        String second = openNewFlow("Second");
        assertThat(listedIds()).containsExactly(second, first);
        double soon = Instant.now().plusSeconds(60).toEpochMilli();
        redis.opsForZSet().add(index, first, soon);
        redis.expire(index, Duration.ofSeconds(60));

        putGraph(first, 0, BookingFlow.graph(serviceId));

        assertThat(listedIds()).containsExactly(first, second);
        double expiry = Instant.now().plus(Duration.ofDays(1)).toEpochMilli();
        assertThat(redis.opsForZSet().score(index, first)).isCloseTo(expiry, within(30_000.0));
        assertThat(redis.getExpire(index)).isGreaterThan(Duration.ofHours(23).toSeconds());
    }

    @Test
    void whenNewFlowIsSaved_thenSessionShowsItsFlowAndVersion() {
        String id = openNewFlow("Booking");
        JsonNode version = save(id, 0).json();

        JsonNode session = admin.get(SESSIONS).json().path("items").get(0);

        assertThat(session.path("id").asString()).isEqualTo(id);
        assertThat(session.path("flowId").asLong())
                .isEqualTo(version.path("flowId").asLong());
        assertThat(session.path("baseVersionId").asLong())
                .isEqualTo(version.path("id").asLong());
        assertThat(session.path("stale").asBoolean()).isFalse();
    }

    @Test
    void whenGraphIsChangedAndSaved_thenUnsavedChangesFollow() {
        String id = openNewFlow("Booking");
        assertThat(hasUnsavedChanges(id)).isFalse();

        putGraph(id, 0, BookingFlow.graph(serviceId));
        assertThat(hasUnsavedChanges(id)).isTrue();

        save(id, 1);
        assertThat(hasUnsavedChanges(id)).isFalse();

        putGraph(id, 1, BookingFlow.graph(serviceId));
        assertThat(hasUnsavedChanges(id)).isTrue();
    }

    @Test
    void whenExistingFlowIsOpened_thenItHasNoUnsavedChanges() {
        String original = openNewFlow("Booking");
        long flowId = save(original, 0).json().path("flowId").asLong();

        assertThat(hasUnsavedChanges(openFlow(flowId))).isFalse();
    }

    @Test
    void whenSessionWasStoredByAnOlderServer_thenItsWorkIsKept() {
        String id = openNewFlow("Booking");
        putGraph(id, 0, BookingFlow.graph(serviceId));
        removeStoredField(id, "session", "savedRevision");
        removeStoredField(id, "summary", "hasUnsavedChanges");

        assertThat(hasUnsavedChanges(id)).isTrue();
        assertThat(admin.get(SESSIONS + "/" + id).status()).isEqualTo(200);
        assertThat(save(id, 1).status()).isEqualTo(200);
        assertThat(hasUnsavedChanges(id)).isFalse();
    }

    @Test
    void whenAnotherSessionSavesTheFlow_thenOnlyTheOlderSessionIsStale() {
        String original = openNewFlow("Booking");
        long flowId = save(original, 0).json().path("flowId").asLong();
        admin.delete(SESSIONS + "/" + original);
        String first = openFlow(flowId);
        String second = openFlow(flowId);
        putGraph(first, 0, BookingFlow.graph(serviceId));
        save(first, 1);

        JsonNode items = admin.get(SESSIONS).json().path("items");

        assertThat(items.size()).isEqualTo(2);
        for (JsonNode item : items) {
            String id = item.path("id").asString();
            assertThat(item.path("stale").asBoolean()).isEqualTo(id.equals(second));
            assertThat(item.path("stale"))
                    .isEqualTo(admin.get(SESSIONS + "/" + id).json().path("stale"));
        }
    }

    @Test
    void whenSessionIsDiscardedOrFinalized_thenItLeavesTheIndex() {
        String discarded = openNewFlow("Discarded");
        String finalized = openNewFlow("Finalized");
        putGraph(finalized, 0, BookingFlow.graph(serviceId));

        admin.delete(SESSIONS + "/" + discarded);
        assertThat(listedIds()).containsExactly(finalized);
        finalizeVersion(finalized, 1);

        assertThat(listedIds()).isEmpty();
        assertThat(redis.hasKey(index)).isFalse();
    }

    @Test
    void whenSessionExpires_thenItIsNotListedAndLeavesTheIndexOnTheNextWrite() {
        String expired = openNewFlow("Expired");
        redis.delete("GUARDIAN:EDITOR:" + expired);
        redis.opsForZSet().add(index, expired, Instant.now().minusSeconds(1).toEpochMilli());
        assertThat(listedIds()).isEmpty();

        String open = openNewFlow("Open");

        assertThat(listedIds()).containsExactly(open);
        assertThat(redis.opsForZSet().range(index, 0, -1)).containsExactly(open);
    }

    @Test
    void whenEditIsRejected_thenIndexIsUnchanged() {
        String id = openNewFlow("Booking");
        Double score = redis.opsForZSet().score(index, id);

        assertThat(admin.put(
                                SESSIONS + "/" + id + "/graph",
                                Map.of("editRevision", 7, "graph", BookingFlow.graph(serviceId)))
                        .code())
                .isEqualTo("STALE_EDIT");

        assertThat(redis.opsForZSet().score(index, id)).isEqualTo(score);
    }

    private boolean hasUnsavedChanges(String id) {
        JsonNode items = admin.get(SESSIONS).json().path("items");
        return StreamSupport.stream(items.spliterator(), false)
                .filter(item -> item.path("id").asString().equals(id))
                .findFirst()
                .orElseThrow()
                .path("hasUnsavedChanges")
                .asBoolean();
    }

    private void removeStoredField(String id, String hashField, String property) {
        String key = "GUARDIAN:EDITOR:" + id;
        String json = redis.<String, String>opsForHash().get(key, hashField);
        String older = json.replaceFirst("\"" + property + "\":[^,]+,", "");
        assertThat(older).isNotEqualTo(json);
        redis.opsForHash().put(key, hashField, older);
    }

    private List<String> listedIds() {
        JsonNode items = admin.get(SESSIONS).json().path("items");
        return StreamSupport.stream(items.spliterator(), false)
                .map(item -> item.path("id").asString())
                .toList();
    }
}
