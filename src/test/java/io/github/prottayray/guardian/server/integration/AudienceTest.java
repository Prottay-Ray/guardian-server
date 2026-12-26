package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class AudienceTest extends FlowIntegrationTest {

    private ApiClient.Response first;
    private ApiClient.Response second;
    private long flowId;
    private ApiClient.Response stagingCredential;

    @BeforeEach
    void finalizeTwoVersions() {
        first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = first.json().path("flowId").asLong();
        second = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        stagingCredential = issue(STAGING);
    }

    @Test
    void whenAudienceHasItsOwnSetting_thenOnlyItsInstancesUseIt() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a", "team-c");
        change(flowId, setting(flowId, STAGING, "team-a", "team-c"), Map.of("enforcementMode", "ENFORCE"));

        for (String team : List.of("team-a", "team-c")) {
            JsonNode page = pull(team);
            assertThat(page.path("audienceId").asString()).isEqualTo(team);
            assertThat(versions(page)).containsExactly(randomId(second), randomId(first));
            assertThat(flow(page).path("publishedVersionId").asString()).isEqualTo(randomId(second));
            assertThat(flow(page).path("enforcementMode").asString()).isEqualTo("ENFORCE");
        }
        for (String other : new String[] {"team-b", null}) {
            JsonNode page = pull(other);
            assertThat(versions(page)).containsExactly(randomId(first));
            assertThat(flow(page).path("publishedVersionId").asString()).isEqualTo(randomId(first));
            assertThat(flow(page).path("enforcementMode").asString()).isEqualTo("MONITOR");
        }
    }

    @Test
    void whenFlowIsOnlyPublishedToAudience_thenOthersDoNotReceiveIt() {
        publish(first, STAGING, "team-a");

        assertThat(versions(pull("team-a"))).containsExactly(randomId(first));
        assertThat(versions(pull("team-b"))).isEmpty();
        assertThat(versions(pull(null))).isEmpty();
    }

    @Test
    void whenFlowIsOffForAudience_thenItStaysOnForOthers() {
        publish(first, STAGING);
        publish(first, STAGING, "team-b");
        change(flowId, setting(flowId, STAGING, "team-b"), Map.of("enabled", false));

        assertThat(flow(pull("team-b")).path("enabled").asBoolean()).isFalse();
        assertThat(flow(pull(null)).path("enabled").asBoolean()).isTrue();
    }

    @Test
    void whenAudienceLeavesSetting_thenItReturnsToTheWholeEnvironment() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a", "team-b");

        change(flowId, setting(flowId, STAGING, "team-a", "team-b"), Map.of("audienceIds", List.of("team-a")));
        assertThat(flow(pull("team-b")).path("publishedVersionId").asString()).isEqualTo(randomId(first));
        assertThat(flow(pull("team-a")).path("publishedVersionId").asString()).isEqualTo(randomId(second));

        String setting = settings(flowId, STAGING) + "/"
                + setting(flowId, STAGING, "team-a").path("id").asLong();
        assertThat(admin.post(setting + "/remove", Map.of("revision", 1)).status())
                .isEqualTo(200);
        assertThat(flow(pull("team-a")).path("publishedVersionId").asString()).isEqualTo(randomId(first));
    }

    @Test
    void whenAudienceIsAlreadyCovered_thenSecondSettingIsRejected() {
        publish(first, STAGING, "team-a", "team-b");

        ApiClient.Response rejected = publish(second, STAGING, "team-b", "team-c");

        assertThat(rejected.code()).isEqualTo("SETTING_EXISTS");
        assertThat(rejected.json().path("audienceIds").toString()).isEqualTo("[\"team-b\"]");
        assertThat(publish(second, DEVELOPMENT, "team-b").status()).isEqualTo(201);
    }

    @Test
    void whenAudienceIsAddedTwiceAtOnce_thenOneIsRejected() {
        List<CompletableFuture<ApiClient.Response>> requests = Stream.of(
                        List.of("team-a", "team-b"), List.of("team-b", "team-c"))
                .map(audiences -> CompletableFuture.supplyAsync(() -> admin.post(
                        settings(flowId, STAGING),
                        Map.of("versionId", first.json().path("id"), "audienceIds", audiences))))
                .toList();

        assertThat(requests.stream().map(request -> request.join().status())).containsExactlyInAnyOrder(201, 409);
    }

    @Test
    void whenEnvironmentIsProduction_thenAudiencesAreRejected() {
        assertThat(publish(first, PRODUCTION, "team-a").code()).isEqualTo("INVALID_REQUEST");
        assertThat(publish(first, PRODUCTION).status()).isEqualTo(201);

        SdkClient sdk = new SdkClient(anonymous(), issue(PRODUCTION), "team-a");
        assertThat(versions(sdk.pull(null).json())).containsExactly(randomId(first));
    }

    @Test
    void whenAudienceIdIsMalformedOrListIsMissing_thenRequestIsRejected() {
        assertThat(publish(first, STAGING, "team a").status()).isEqualTo(400);
        assertThat(publish(first, STAGING, "").status()).isEqualTo(400);

        publish(first, STAGING);
        JsonNode setting = setting(flowId, STAGING);
        assertThat(admin.put(
                                settings(flowId, STAGING) + "/"
                                        + setting.path("id").asLong(),
                                Map.of(
                                        "revision",
                                        0,
                                        "versionId",
                                        first.json().path("id"),
                                        "enforcementMode",
                                        "ENFORCE"))
                        .status())
                .isEqualTo(400);
    }

    @Test
    void whenAudienceHeaderIsChanged_thenSignatureIsRejected() {
        publish(first, STAGING, "team-a");

        assertThat(new SdkClient(anonymous(), stagingCredential, "team-b")
                        .pull(null, Map.of("X-Audience-ID", "team-a"))
                        .status())
                .isEqualTo(401);
        assertThat(new SdkClient(anonymous(), stagingCredential)
                        .pull(null, Map.of("X-Audience-ID", "team-a"))
                        .status())
                .isEqualTo(401);
    }

    @Test
    void whenFlowIsPublishedInOneEnvironment_thenOthersNeverReceiveIt() {
        publish(first, DEVELOPMENT);
        publish(first, DEVELOPMENT, "team-a");

        assertThat(versions(pull(null))).isEmpty();
        assertThat(versions(pull("team-a"))).isEmpty();
        JsonNode development =
                new SdkClient(anonymous(), issue(DEVELOPMENT)).pull(null).json();
        assertThat(versions(development)).containsExactly(randomId(first));
        assertThat(development.path("environment").path("type").asString()).isEqualTo("DEVELOPMENT");
    }

    @Test
    void whenAudiencesWereUsed_thenTheyAreSuggestedInThatEnvironment() {
        publish(first, STAGING, "team-b", "team-a");
        change(flowId, setting(flowId, STAGING, "team-a", "team-b"), Map.of("audienceIds", List.of("team-c")));
        publish(first, DEVELOPMENT, "team-d");

        assertThat(admin.get("/api/v1/environments/" + STAGING + "/audiences")
                        .json()
                        .path("audienceIds")
                        .toString())
                .isEqualTo("[\"team-a\",\"team-b\",\"team-c\"]");
    }

    private ApiClient.Response issue(long environmentId) {
        return admin.post("/api/v1/services/" + serviceId + "/credentials", Map.of("environmentId", environmentId));
    }

    private JsonNode pull(String audienceId) {
        ApiClient.Response response = new SdkClient(anonymous(), stagingCredential, audienceId).pull(null);
        assertThat(response.status()).isEqualTo(200);
        return response.json();
    }

    private static List<String> versions(JsonNode page) {
        return StreamSupport.stream(page.path("flows").spliterator(), false)
                .flatMap(flow -> StreamSupport.stream(flow.path("versionIds").spliterator(), false))
                .map(JsonNode::asString)
                .toList();
    }

    private static JsonNode flow(JsonNode page) {
        return page.path("flows").get(0);
    }
}
