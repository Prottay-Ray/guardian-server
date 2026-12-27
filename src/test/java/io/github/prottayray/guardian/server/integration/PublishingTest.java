package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class PublishingTest extends FlowIntegrationTest {

    private ApiClient.Response first;
    private long flowId;

    @BeforeEach
    void finalizeFirstVersion() {
        first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = first.json().path("flowId").asLong();
    }

    @Test
    void whenOnlyTheVersionIsGiven_thenItIsMonitoredInTheWholeEnvironment() {
        ApiClient.Response published = admin.post(settings(flowId, STAGING), Map.of("versionId", id(first)));

        JsonNode setting = published.json().path("settings").get(0);
        assertThat(published.status()).isEqualTo(201);
        assertThat(setting.path("environmentId").asLong()).isEqualTo(STAGING);
        assertThat(setting.path("audienceIds").isEmpty()).isTrue();
        assertThat(setting.path("enforcementMode").asString()).isEqualTo("MONITOR");
        assertThat(setting.path("enabled").asBoolean()).isTrue();
    }

    @Test
    void whenFieldIsMisspelled_thenNothingIsPublishedAndTheAnswerNamesIt() {
        ApiClient.Response refused =
                admin.post(settings(flowId, STAGING), Map.of("versionId", id(first), "audienceIDs", List.of(1)));

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.code()).isEqualTo("INVALID_REQUEST");
        assertThat(refused.json().path("errors").toString())
                .contains("\"field\":\"audienceIDs\"", "\"message\":\"is not a known field\"");
        assertThat(history("?environmentId=" + STAGING).isEmpty()).isTrue();
    }

    @Test
    void whenVersionsDifferPerEnvironment_thenEachKeepsItsOwn() {
        ApiClient.Response second = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        publish(second, DEVELOPMENT);
        publish(first, PRODUCTION);

        change(flowId, setting(flowId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));

        assertThat(setting(flowId, DEVELOPMENT).path("version").asInt()).isEqualTo(2);
        assertThat(setting(flowId, DEVELOPMENT).path("enforcementMode").asString())
                .isEqualTo("ENFORCE");
        assertThat(setting(flowId, PRODUCTION).path("version").asInt()).isEqualTo(1);
        assertThat(setting(flowId, PRODUCTION).path("enforcementMode").asString())
                .isEqualTo("MONITOR");
    }

    @Test
    void whenSettingChanges_thenHistoryShowsBeforeAndAfter() {
        publish(first);
        JsonNode published = setting(flowId, DEVELOPMENT);
        change(flowId, published, Map.of("enforcementMode", "ENFORCE", "comment", "Ready"));
        JsonNode current = setting(flowId, DEVELOPMENT);
        admin.post(path(current) + "/remove", Map.of("revision", current.path("revision"), "comment", "Too early"));
        publish(first, STAGING);

        JsonNode history = history("?environmentId=" + DEVELOPMENT);

        assertThat(history.size()).isEqualTo(3);
        assertThat(history.get(0).path("after").isNull()).isTrue();
        assertThat(history.get(0).path("before").path("enforcementMode").asString())
                .isEqualTo("ENFORCE");
        assertThat(history.get(0).path("comment").asString()).isEqualTo("Too early");
        assertThat(history.get(1).path("comment").asString()).isEqualTo("Ready");
        assertThat(history.get(1).path("before").path("enforcementMode").asString())
                .isEqualTo("MONITOR");
        assertThat(history.get(2).path("before").isNull()).isTrue();
        assertThat(history("").size()).isEqualTo(4);
        history.forEach(entry -> assertThat(entry.path("settingId")).isEqualTo(published.path("id")));
        assertThat(history("").get(0).path("settingId")).isNotEqualTo(published.path("id"));
        assertThat(setting(flowId, DEVELOPMENT)).isNull();
    }

    @Test
    void whenOnlyTheModeChanges_thenVersionKeepsItsPublicationDate() {
        publish(first);
        JsonNode before = setting(flowId, DEVELOPMENT);

        change(flowId, before, Map.of("enforcementMode", "ENFORCE"));

        JsonNode after = setting(flowId, DEVELOPMENT);
        assertThat(after.path("publishedAt")).isEqualTo(before.path("publishedAt"));
        assertThat(after.path("modifiedAt")).isNotEqualTo(before.path("modifiedAt"));
    }

    @Test
    void whenSettingIsUnchanged_thenHistoryStaysTheSame() {
        publish(first);

        assertThat(publish(first).status()).isEqualTo(200);

        assertThat(history("").size()).isEqualTo(1);
        assertThat(setting(flowId, DEVELOPMENT).path("revision").asLong()).isZero();
    }

    @Test
    void whenRevisionIsOutdated_thenChangeAndRemovalAreRejected() {
        publish(first);
        JsonNode outdated = setting(flowId, DEVELOPMENT);
        change(flowId, outdated, Map.of("enabled", false));

        assertThat(change(flowId, outdated, Map.of("enforcementMode", "ENFORCE"))
                        .code())
                .isEqualTo("STALE_EDIT");
        assertThat(admin.post(path(outdated) + "/remove", Map.of("revision", 0)).code())
                .isEqualTo("STALE_EDIT");
        assertThat(setting(flowId, DEVELOPMENT).path("enabled").asBoolean()).isFalse();
    }

    @Test
    void whenChangesAreConcurrent_thenOnlyOneIsApplied() {
        publish(first);
        JsonNode setting = setting(flowId, DEVELOPMENT);

        List<Integer> statuses = runConcurrently(() -> change(flowId, setting, Map.of("enforcementMode", "ENFORCE")));

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(3);
    }

    @Test
    void whenFlowIsPublishedTwiceAtOnce_thenThereIsOneSetting() {
        List<Integer> statuses =
                runConcurrently(() -> admin.post(settings(flowId, DEVELOPMENT), Map.of("versionId", id(first))));

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(3);
        assertThat(count("flow_setting")).isEqualTo(1);
    }

    @Test
    void whenNothingWouldBeEnabled_thenPublishingIsRejected() {
        ApiClient.Response withoutPropagation = finalizeNextVersion(flowId, BookingFlow.graphWithoutContext(serviceId));

        assertThat(admin.post(
                                settings(flowId, DEVELOPMENT),
                                Map.of("versionId", id(withoutPropagation), "enforcementMode", "CONTEXT_ONLY"))
                        .code())
                .isEqualTo("NOTHING_ENABLED");
        assertThat(publish(withoutPropagation).status()).isEqualTo(201);
    }

    // A release with a stricter rule must not stop people from going back to what worked.
    @Test
    void whenFinalizedVersionBreaksNewerRule_thenPeopleCanStillGoBackToIt() {
        publish(finalizeNextVersion(flowId, BookingFlow.graph(serviceId)));
        changeFinalized("update stage_identifier set request_matcher = 'request.method == ''post''' where stage_id in "
                + "(select id from stage where flow_version_id = " + id(first) + " and name = 'Complete booking')");

        assertThat(publish(first).status()).isEqualTo(200);
        assertThat(setting(flowId, DEVELOPMENT).path("version").asInt()).isEqualTo(1);
    }

    @Test
    void whenFinalizedVersionWouldGiveRunsAway_thenItIsNotPublished() {
        changeFinalized(
                "update stage set storage_policy = 'CLIENT' where name = 'Verify payment' and flow_version_id = "
                        + id(first));

        ApiClient.Response refused = publish(first);

        assertThat(refused.code()).isEqualTo("FLOW_INVALID");
        assertThat(refused.json().path("errors").toString()).contains("COOKIE_AFTER_LOOKUP");
    }

    @Test
    void whenEnvironmentOrVersionIsUnsuitable_thenPublishingIsRejected() {
        long otherVersion = id(finalizeNewFlow("Refund", BookingFlow.graph(serviceId)));
        admin.patch("/api/v1/environments/" + STAGING, Map.of("status", "INACTIVE"));

        assertThat(publish(first, STAGING).status()).isEqualTo(409);
        assertThat(publish(first, 999).status()).isEqualTo(404);
        assertThat(admin.post(settings(flowId, DEVELOPMENT), Map.of("versionId", otherVersion))
                        .status())
                .isEqualTo(404);
    }

    @Test
    void whenFlowIsOnInEnvironment_thenEnvironmentCannotBeSwitchedOff() {
        publish(first, STAGING);
        String environment = "/api/v1/environments/" + STAGING;

        ApiClient.Response rejected = admin.patch(environment, Map.of("status", "INACTIVE"));
        assertThat(rejected.code()).isEqualTo("ENVIRONMENT_IN_USE");
        assertThat(rejected.json().path("flows").get(0).path("name").asString()).isEqualTo("Booking");

        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        assertThat(admin.patch(environment, Map.of("status", "INACTIVE")).status())
                .isEqualTo(200);
        assertThat(admin.delete(environment).code()).isEqualTo("ENVIRONMENT_IN_USE");
    }

    @Test
    void whenFlowIsArchived_thenItIsReadOnlyUntilRestored() {
        String flow = "/api/v1/flows/" + flowId;
        publish(first);
        assertThat(admin.patch(flow, Map.of("status", "ARCHIVED")).code()).isEqualTo("FLOW_PUBLISHED");

        switchOff(flowId);
        assertThat(admin.patch(flow, Map.of("status", "ARCHIVED")).status()).isEqualTo(200);
        assertThat(publish(first).code()).isEqualTo("FLOW_ARCHIVED");
        assertThat(admin.patch(flow, Map.of("name", "Renamed")).code()).isEqualTo("FLOW_ARCHIVED");
        assertThat(save(openFlow(flowId), 0).code()).isEqualTo("FLOW_ARCHIVED");

        assertThat(admin.patch(flow, Map.of("status", "ACTIVE")).status()).isEqualTo(200);
        assertThat(publish(first).status()).isEqualTo(200);
    }

    private static List<Integer> runConcurrently(Supplier<ApiClient.Response> request) {
        List<CompletableFuture<ApiClient.Response>> responses = IntStream.range(0, 4)
                .mapToObj(index -> CompletableFuture.supplyAsync(request))
                .toList();
        return responses.stream().map(response -> response.join().status()).toList();
    }

    private String path(JsonNode setting) {
        return settings(flowId, setting.path("environmentId").asLong()) + "/"
                + setting.path("id").asLong();
    }

    private JsonNode history(String query) {
        return admin.get("/api/v1/flows/" + flowId + "/publications" + query)
                .json()
                .path("items");
    }

    private static long id(ApiClient.Response version) {
        return version.json().path("id").asLong();
    }

    // As if an earlier release had finalized it. The triggers of the database would refuse the change.
    private void changeFinalized(String statement) {
        jdbc.sql("do $$ begin set local session_replication_role = replica; " + statement + "; end $$")
                .update();
    }
}
