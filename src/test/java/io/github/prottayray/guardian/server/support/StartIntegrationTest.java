package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.prottayray.guardian.server.service.WaitingVersionService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

// Three versions of a flow, and what tests need to watch how they start in Staging.
public abstract class StartIntegrationTest extends FlowIntegrationTest {

    protected ApiClient.Response first;
    protected ApiClient.Response second;
    protected ApiClient.Response third;
    protected ApiClient.Response credential;
    protected long flowId;

    @Autowired
    protected WaitingVersionService waiting;

    @BeforeEach
    void finalizeVersions() {
        first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = first.json().path("flowId").asLong();
        second = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        third = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        credential = issue(serviceId);
    }

    protected ApiClient.Response issue(long service) {
        return admin.post("/api/v1/services/" + service + "/credentials", Map.of("environmentId", STAGING));
    }

    protected RunningInstance instance(String id, String audienceId) {
        return new RunningInstance(new SdkClient(anonymous(), credential, audienceId).as(id));
    }

    protected RunningInstance instance(String id) {
        return instance(id, null);
    }

    protected JsonNode start(String... audienceIds) {
        return setting(flowId, STAGING, audienceIds).path("start");
    }

    protected void assertWaits(String... audienceIds) {
        waiting.startAllReady();
        assertThat(start(audienceIds).path("state").asString()).isEqualTo("WAITING");
    }

    // Another round can start it at the same moment.
    protected void assertStarts(String... audienceIds) {
        waiting.startAllReady();
        await().atMost(Duration.ofSeconds(20))
                .until(() -> "STARTED".equals(start(audienceIds).path("state").asString()));
    }

    protected static void assertUse(
            JsonNode flow, ApiClient.Response published, ApiClient.Response next, ApiClient.Response previous) {
        assertThat(flow.path("publishedVersionId").asStringOpt()).isEqualTo(idOf(published));
        assertThat(flow.path("nextVersionId").asStringOpt()).isEqualTo(idOf(next));
        assertThat(flow.path("previousVersionId").asStringOpt()).isEqualTo(idOf(previous));
    }

    private static Optional<String> idOf(ApiClient.Response version) {
        return Optional.ofNullable(version).map(FlowIntegrationTest::randomId);
    }

    protected ApiClient.Response post(ApiClient person, String action, String... audienceIds) {
        JsonNode setting = setting(flowId, STAGING, audienceIds);
        return person.post(
                settings(flowId, STAGING) + "/" + setting.path("id").asLong() + "/" + action,
                Map.of("revision", setting.path("revision").asLong()));
    }

    protected JsonNode rollout() {
        return admin.get("/api/v1/flows/" + flowId + "/environments/" + STAGING + "/rollout")
                .json()
                .path("settings")
                .get(0);
    }

    protected List<String> actions() {
        return StreamSupport.stream(
                        admin.get("/api/v1/audit-events?environmentId=" + STAGING)
                                .json()
                                .path("items")
                                .spliterator(),
                        false)
                .map(event -> event.path("action").asString())
                .toList();
    }

    // As if its last request had been before this time.
    protected void moveBack(String instanceId, Duration duration) {
        String key = "SDK:INSTANCES:{" + serviceId + ":" + STAGING + "}";
        String json = (String) redis.opsForHash().get(key, instanceId);
        Instant then = Instant.now().minus(duration);
        redis.opsForHash()
                .put(key, instanceId, json.replaceAll("\"lastSeenAt\":[^,}]+", "\"lastSeenAt\":\"" + then + "\""));
        redis.opsForZSet().add(key + ":TIMES", instanceId, then.toEpochMilli());
    }
}
