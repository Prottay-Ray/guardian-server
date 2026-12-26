package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.COMPLETE;
import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.INITIATE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class InstanceStateTest extends FlowIntegrationTest {

    // A type that this server does not know.
    private static final String ANY_STORAGE = "\"POSTGRES\"";
    private static final String NO_STORAGE = "null";

    private ApiClient.Response version;
    private String versionId;
    private long flowId;
    private SdkClient sdk;

    @BeforeEach
    void connect() {
        version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        versionId = randomId(version);
        flowId = version.json().path("flowId").asLong();
        publish(version);
        sdk = connectTo(serviceId, null);
    }

    @Test
    void whenInstanceHasNotReported_thenNothingIsClaimed() {
        JsonNode service = rollout().path("items").get(0);

        assertThat(service.path("connectedInstances").asInt()).isEqualTo(1);
        assertThat(service.path("reportingInstances").asInt()).isZero();
        assertThat(service.path("problems").isEmpty()).isTrue();
        assertThat(rollout().path("stages"))
                .hasSize(5)
                .allMatch(stage -> stage.path("lastRequestAt").isNull());
    }

    @Test
    void whenStageFitsNoHandler_thenRolloutNamesIt() {
        assertThat(sdk.report(state(ANY_STORAGE, versionId, "null", List.of(CREATE), List.of()))
                        .status())
                .isEqualTo(204);
        SdkClient other = sdk.as("instance-2");
        other.pull(null);
        other.report(state(ANY_STORAGE, versionId, "null", List.of(CREATE), List.of()));

        JsonNode service = rollout().path("items").get(0);

        assertThat(service.path("reportingInstances").asInt()).isEqualTo(2);
        assertThat(service.path("problems").toString())
                .isEqualTo("[{\"code\":\"STAGE_UNHANDLED\",\"stageKey\":\"%s\",\"stageName\":\"Create booking\","
                                .formatted(CREATE)
                        + "\"instances\":2}]");
    }

    @Test
    void whenVersionCannotBeUsed_thenRolloutSaysWhyUntilTheNextReport() {
        sdk.report(state(ANY_STORAGE, versionId, "\"RULE_UNKNOWN\"", List.of(), List.of()));
        JsonNode problem = rollout().path("items").get(0).path("problems").get(0);
        assertThat(problem.path("code").asString()).isEqualTo("RULE_UNKNOWN");
        assertThat(problem.path("stageKey").isNull()).isTrue();

        sdk.report(state(ANY_STORAGE, versionId, "null", List.of(), List.of()));
        assertThat(rollout().path("items").get(0).path("problems").isEmpty()).isTrue();
    }

    @Test
    void whenStageGetsRequest_thenItsTimeStaysAfterLaterReports() {
        assertThat(sdk.report(state(ANY_STORAGE, versionId, "null", List.of(), List.of(CREATE)))
                        .status())
                .isEqualTo(204);
        sdk.report(state(ANY_STORAGE, versionId, "null", List.of(), List.of()));
        assertThat(redis.keys("SDK:STAGE_REQUESTS:*"))
                .singleElement()
                .satisfies(
                        key -> assertThat(redis.getExpire(key, TimeUnit.DAYS)).isBetween(89L, 90L));

        JsonNode stages = rollout().path("stages");

        assertThat(stages.get(0).path("stageKey").asString()).isEqualTo(CREATE.toString());
        assertThat(stages.get(0).path("lastRequestAt").asString()).endsWith(":00Z");
        assertThat(stages.get(1).path("lastRequestAt").isNull()).isTrue();
    }

    @Test
    void whenInstanceHasNoServerSideStorage_thenOnlyStagesThatNeedItAreNamed() {
        sdk.report(state(NO_STORAGE, versionId, "null", List.of(), List.of()));

        JsonNode problems = rollout().path("items").get(0).path("problems");

        // The first stage keeps its run in the cookie. The last one gets it from Redis.
        assertThat(problems)
                .extracting(problem -> problem.path("code").asString())
                .containsOnly("SERVER_STORAGE_MISSING");
        assertThat(problems)
                .extracting(problem -> problem.path("stageKey").asString())
                .contains(INITIATE.toString(), COMPLETE.toString())
                .doesNotContain(CREATE.toString());
    }

    @Test
    void whenInstancesHaveNoServerSideStorage_thenCheckBeforePublishingWarnsButPublishingWorks() {
        assertThat(check(DEVELOPMENT, "").path("warnings").isEmpty()).isTrue();
        sdk.report(state(NO_STORAGE, versionId, "null", List.of(), List.of()));

        JsonNode warning = check(DEVELOPMENT, "").path("warnings").get(0);

        assertThat(warning.path("code").asString()).isEqualTo("SERVER_STORAGE_MISSING");
        assertThat(warning.path("serviceId").asLong()).isEqualTo(serviceId);
        assertThat(warning.path("instances").asInt()).isEqualTo(1);
        assertThat(check(STAGING, "").path("warnings").isEmpty()).isTrue();
        // It is not one of this audience.
        assertThat(check(DEVELOPMENT, "eu").path("warnings").isEmpty()).isTrue();
        assertThat(publish(finalizeNextVersion(flowId, BookingFlow.graph(serviceId)), DEVELOPMENT, "eu")
                        .status())
                .isEqualTo(201);
    }

    @Test
    void whenReportIsAboutSomethingElse_thenItIsIgnored() {
        long otherService = createService("other-service");
        String foreign = randomId(finalizeNewFlow("Other", BookingFlow.graph(otherService)));
        SdkClient stranger = connectTo(otherService, null);

        stranger.report(state(NO_STORAGE, versionId, "\"VERSION_INVALID\"", List.of(CREATE), List.of(CREATE)));
        sdk.report(state(ANY_STORAGE, foreign, "\"VERSION_INVALID\"", List.of(CREATE), List.of(CREATE)));
        sdk.report(state(ANY_STORAGE, versionId, "null", List.of(UUID.randomUUID()), List.of(UUID.randomUUID())));

        assertThat(rollout().path("items").get(0).path("problems").isEmpty()).isTrue();
        assertThat(rollout().path("stages"))
                .allMatch(stage -> stage.path("lastRequestAt").isNull());
    }

    @Test
    void whenInstanceNeverAskedForSettings_thenItsReportTakesNoSpace() {
        sdk.as("unknown").report(state(ANY_STORAGE, versionId, "null", List.of(), List.of(CREATE)));

        assertThat(redis.keys("SDK:INSTANCE_STATE:*")).isEmpty();
        assertThat(redis.keys("SDK:STAGE_REQUESTS:*")).isEmpty();
    }

    @Test
    void whenReportIsWrong_thenItIsRefused() {
        String tooMany = String.join(",", Collections.nCopies(201, "{\"flowVersionId\":\"" + versionId + "\"}"));

        for (String body : List.of(
                "{}",
                "{\"serverSideStorage\":\"redis://user:secret\",\"versions\":[]}",
                "{\"serverSideStorage\":\"REDIS\",\"versions\":[{\"flowVersionId\":\"7\"}]}",
                state(ANY_STORAGE, versionId, "\"user 7\"", List.of(), List.of()),
                "{\"serverSideStorage\":\"REDIS\",\"versions\":[" + tooMany + "]}")) {
            assertThat(sdk.report(body).code()).isEqualTo("INVALID_REQUEST");
        }
        assertThat(sdk.report("{\"serverSideStorage\":\"REDIS\",\"versions\":[],\"later\":1}")
                        .status())
                .isEqualTo(204);
    }

    private SdkClient connectTo(long service, String audienceId) {
        SdkClient client = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + service + "/credentials", IN_DEVELOPMENT), audienceId);
        client.pull(null);
        return client;
    }

    private JsonNode rollout() {
        return admin.get("/api/v1/flows/" + flowId + "/environments/" + DEVELOPMENT + "/rollout")
                .json();
    }

    private JsonNode check(long environmentId, String audienceIds) {
        return admin.get("/api/v1/flows/" + flowId + "/environments/" + environmentId + "/publication-check?versionId="
                        + version.json().path("id").asLong() + "&audienceIds=" + audienceIds)
                .json();
    }

    private static String state(
            String storage, String versionId, String problem, List<UUID> unhandled, List<UUID> matched) {
        return "{\"serverSideStorage\":%s,\"versions\":[{\"flowVersionId\":\"%s\",\"problem\":%s,\"unhandledStageKeys\":%s,\"matchedStageKeys\":%s}]}"
                .formatted(storage, versionId, problem, list(unhandled), list(matched));
    }

    private static String list(List<UUID> keys) {
        return keys.stream().map(key -> "\"" + key + "\"").toList().toString();
    }
}
