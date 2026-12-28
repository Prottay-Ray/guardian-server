package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

@TestPropertySource(properties = "guardian.sdk.url=https://guardian.test")
class ServiceInstanceTest extends FlowIntegrationTest {

    private ApiClient.Response credential;

    @BeforeEach
    void issueCredential() {
        credential = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT);
    }

    @Test
    void whenServiceNeverConnected_thenThatIsSaid() {
        JsonNode connections = connections();

        assertThat(connections.path("serverUrl").asString()).isEqualTo("https://guardian.test");
        assertThat(connections.path("items").size()).isEqualTo(3);
        assertThat(connections.path("items").get(0).path("connectedInstances").asInt())
                .isZero();
        assertThat(connections.path("items").get(0).path("lastSeenAt").isNull()).isTrue();
        assertThat(instances()).isEmpty();
    }

    @Test
    void whenInstanceAsks_thenItIsListedWithWhatItSent() {
        sdk("first", "eu").pullKnowing("0".repeat(64));

        JsonNode instance = instances().get(0);

        assertThat(instance.path("id").asString()).isEqualTo("first");
        assertThat(instance.path("connected").asBoolean()).isTrue();
        assertThat(instance.path("address").asString()).isEqualTo("127.0.0.1");
        assertThat(instance.path("audienceId").asString()).isEqualTo("eu");
        assertThat(instance.path("credentialId")).isEqualTo(credential.json().path("credentialId"));
        assertThat(instance.path("sdkName").asString()).isEqualTo("guardian-java-sdk");
        assertThat(instance.path("sdkVersion").asString()).isEqualTo("1.4.0");
        assertThat(connections().path("items").get(0).path("connectedInstances").asInt())
                .isEqualTo(1);
        assertThat(connections().path("items").get(1).path("connectedInstances").asInt())
                .isZero();
    }

    @Test
    void whenClientIsUnknown_thenItsNameIsNotKept() {
        sdk("first", null).pull(null, Map.of("User-Agent", "<script>/1.0"));

        assertThat(instances().get(0).path("sdkName").isNull()).isTrue();
        assertThat(instances().get(0).path("sdkVersion").isNull()).isTrue();
    }

    @Test
    void whenRequestIsRejected_thenInstanceIsNotRecorded() {
        SdkClient sdk = sdk("first", null);
        Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());
        headers.put("X-Signature", "0".repeat(64));

        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(401);

        assertThat(instances()).isEmpty();
    }

    @Test
    void whenInstanceStops_thenItIsNoLongerConnectedAndForgottenLater() {
        sdk("old", null).pull(null);
        sdk("stopped", null).pull(null);
        moveBack("old", Duration.ofMinutes(61));
        moveBack("stopped", Duration.ofMinutes(2));

        assertThat(ids()).containsExactly("stopped");
        assertThat(instances().get(0).path("connected").asBoolean()).isFalse();
        JsonNode connection = connections().path("items").get(0);
        assertThat(connection.path("connectedInstances").asInt()).isZero();
        assertThat(connection.path("lastSeenAt").isNull()).isFalse();

        sdk("new", null).pull(null);

        assertThat(ids()).containsExactly("new", "stopped");
        assertThat(redis.opsForHash().size(key())).isEqualTo(2);
        assertThat(redis.getExpire(key())).isPositive();
    }

    @Test
    void whenAllInstancesStoppedLongAgo_thenTheLatestIsStillKnown() {
        sdk("older", null).pull(null);
        sdk("latest", null).pull(null);
        moveBack("older", Duration.ofDays(3));
        moveBack("latest", Duration.ofDays(2));

        assertThat(ids()).containsExactly("latest");
    }

    @Test
    void whenThereAreTooManyInstances_thenTheOldestAreDropped() {
        sdk("oldest", null).pull(null);
        moveBack("oldest", Duration.ofMinutes(5));
        long now = System.currentTimeMillis();
        for (int index = 0; index < 5000; index++) {
            redis.opsForZSet().add(key() + ":TIMES", "filler-" + index, now - 1000);
        }

        sdk("newest", null).pull(null);

        assertThat(redis.opsForZSet().size(key() + ":TIMES")).isEqualTo(5000);
        assertThat(ids()).containsExactly("newest");
    }

    @Test
    void whenFlowIsPublished_thenRolloutCountsInstancesThatHaveIt() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        assertThat(rollout(flowId)).isEmpty();
        publish(version);
        SdkClient first = sdk("first", null);
        String snapshot = first.pull(null).json().path("snapshotId").asString();
        sdk("second", null).pull(null);
        assertCounts(flowId, 2, 0);

        assertThat(first.pullKnowing(snapshot).status()).isEqualTo(304);
        assertCounts(flowId, 2, 1);

        // An unrelated flow changes the snapshot, but not what the instance knows about this one.
        publish(finalizeNewFlow("Refund", BookingFlow.graph(serviceId)));
        assertThat(first.pullKnowing(snapshot).status()).isEqualTo(200);
        assertCounts(flowId, 2, 1);

        switchOff(flowId);
        String changed = first.pullKnowing(snapshot).json().path("snapshotId").asString();
        assertCounts(flowId, 2, 0);
        first.pullKnowing(changed);
        assertCounts(flowId, 2, 1);
    }

    /*
     * Until version 24 of the schema, a mode had another name, and an instance only gets the new one with its next
     * request.
     */
    @Test
    void whenInstanceAskedBeforeTheModeWasRenamed_thenRolloutCountsItAfterItsNextRequest() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        publish(version);
        change(flowId, setting(flowId, DEVELOPMENT), Map.of("enforcementMode", "CONTEXT_ONLY"));
        SdkClient sdk = sdk("first", null);
        String snapshot = sdk.pull(null).json().path("snapshotId").asString();
        sdk.pullKnowing(snapshot);
        assertCounts(flowId, 1, 1);
        String stored = redis.opsForValue().get("SDK:SETTINGS:" + snapshot);
        redis.delete("SDK:SETTINGS:" + snapshot);
        redis.opsForValue().set("SDK:FLOW_STATES:" + snapshot, stored.replace("CONTEXT_ONLY", "DISABLED"));

        assertCounts(flowId, 1, 0);
        sdk.pullKnowing(snapshot);
        assertCounts(flowId, 1, 1);
    }

    @Test
    void whenAudienceHasItsOwnSetting_thenEachInstanceCountsOnce() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        long flowId = version.json().path("flowId").asLong();
        publish(version);
        publish(version, DEVELOPMENT, "eu");
        sdk("first", "eu").pull(null);
        sdk("second", "us").pull(null);
        sdk("third", null).pull(null);

        List<JsonNode> rollout = rollout(flowId);

        assertThat(rollout).hasSize(2);
        assertThat(rollout.get(0).path("connectedInstances").asInt()).isEqualTo(2);
        assertThat(rollout.get(1).path("connectedInstances").asInt()).isEqualTo(1);
        assertThat(rollout.get(1).path("settingId"))
                .isEqualTo(setting(flowId, DEVELOPMENT, "eu").path("id"));
    }

    @Test
    void whenServiceOrEnvironmentIsUnknown_thenItIsNotFound() {
        assertThat(admin.get("/api/v1/services/99/connections").status()).isEqualTo(404);
        assertThat(admin.get("/api/v1/services/99/environments/1/instances").status())
                .isEqualTo(404);
        assertThat(admin.get("/api/v1/services/" + serviceId + "/environments/99/instances")
                        .status())
                .isEqualTo(404);
        assertThat(admin.get("/api/v1/flows/99/environments/1/rollout").status())
                .isEqualTo(404);
    }

    private void assertCounts(long flowId, int connected, int updated) {
        JsonNode service = rollout(flowId).get(0);
        assertThat(service.path("serviceName").asString()).isEqualTo("booking");
        assertThat(service.path("connectedInstances").asInt()).isEqualTo(connected);
        assertThat(service.path("updatedInstances").asInt()).isEqualTo(updated);
    }

    private SdkClient sdk(String instanceId, String audienceId) {
        return new SdkClient(anonymous(), credential, audienceId).as(instanceId);
    }

    private void moveBack(String instanceId, Duration duration) {
        String json = (String) redis.opsForHash().get(key(), instanceId);
        Instant then = Instant.now().minus(duration);
        redis.opsForHash()
                .put(key(), instanceId, json.replaceAll("\"lastSeenAt\":[^,}]+", "\"lastSeenAt\":\"" + then + "\""));
        redis.opsForZSet().add(key() + ":TIMES", instanceId, then.toEpochMilli());
    }

    private String key() {
        return "SDK:INSTANCES:{" + serviceId + ":" + DEVELOPMENT + "}";
    }

    private JsonNode connections() {
        return admin.get("/api/v1/services/" + serviceId + "/connections").json();
    }

    private List<String> ids() {
        return instances().stream()
                .map(instance -> instance.path("id").asString())
                .toList();
    }

    private List<JsonNode> instances() {
        return items("/api/v1/services/" + serviceId + "/environments/" + DEVELOPMENT + "/instances");
    }

    private List<JsonNode> rollout(long flowId) {
        return items("/api/v1/flows/" + flowId + "/environments/" + DEVELOPMENT + "/rollout");
    }

    private List<JsonNode> items(String path) {
        return StreamSupport.stream(admin.get(path).json().path("items").spliterator(), false)
                .toList();
    }
}
