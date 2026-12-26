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
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

// Compares the times that the SDK receives. Time passes by moving everything stored into the past.
class RolloutTest extends FlowIntegrationTest {

    private static final int AT_ONCE = 0;
    private static final int LOADING = 60;
    private static final int A_DAY = 86_400;

    private ApiClient.Response first;
    private ApiClient.Response second;
    private ApiClient.Response third;
    private ApiClient.Response credential;
    private long flowId;

    @BeforeEach
    void finalizeVersions() {
        first = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = first.json().path("flowId").asLong();
        second = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        third = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        credential = admin.post("/api/v1/services/" + serviceId + "/credentials", Map.of("environmentId", STAGING));
    }

    @Test
    void whenFlowIsNew_thenItStartsAfterOneMinute() {
        publish(first, STAGING);

        assertUse(null, first, LOADING, null);
    }

    @Test
    void whenNextVersionIsPublished_thenTheOldOneRunsForOneMinute() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);

        assertUse(null, second, LOADING, first);
    }

    @Test
    void whenVersionIsRolledBack_thenItRunsAtOnce() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);
        pass(100);
        publish(first, STAGING);

        assertUse(null, first, AT_ONCE, second);
    }

    @Test
    void whenVersionIsReplacedWithinTheMinute_thenTheRunningOneStaysThePrevious() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);
        pass(40);
        publish(third, STAGING);
        assertUse(null, third, LOADING, first);

        pass(10);
        publish(second, STAGING);
        assertUse(null, second, 10, first);
    }

    @Test
    void whenRollbackHappensWithinTheMinute_thenTheRunningVersionHasNoPrevious() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);
        pass(10);
        publish(first, STAGING);

        assertUse(null, first, AT_ONCE, null);
    }

    @Test
    void whenModeOrSwitchChanges_thenTimesStay() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);
        pass(20);

        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "ENFORCE"));
        assertUse(null, second, 40, first);
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        assertUse(null, second, 40, first);
        change(flowId, setting(flowId, STAGING), Map.of("enabled", true));
        assertUse(null, second, 40, first);
    }

    @Test
    void whenFlowWasOff_thenThereIsNoPreviousVersion() {
        publish(first, STAGING);
        pass(100);
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        publish(second, STAGING);

        assertUse(null, second, LOADING, null);
    }

    @Test
    void whenSettingIsAddedAgain_thenServicesLoadItAgain() {
        publish(first, STAGING);
        publish(second, STAGING);
        pass(100);
        remove();
        pass(100);
        publish(first, STAGING);
        assertUse(null, first, LOADING, null);

        pass(20);
        publish(second, STAGING);
        assertUse(null, second, 40, null);
    }

    @Test
    void whenAudienceGetsItsOwnSetting_thenItContinuesFromTheWholeEnvironment() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING, "team-a");
        assertUse("team-a", second, LOADING, first);
        assertUse("team-b", first, AT_ONCE, null);

        publish(first, STAGING, "team-b");
        assertUse("team-b", first, AT_ONCE, null);
    }

    @Test
    void whenAudienceJoinsSetting_thenOnlyThisAudienceWaits() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING, "team-a");
        pass(100);

        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("audienceIds", List.of("team-a", "team-b")));

        assertUse("team-a", second, AT_ONCE, first);
        assertUse("team-b", second, LOADING, first);
        assertSeconds(setting(flowId, STAGING, "team-a", "team-b").path("effectiveAt"), LOADING);
    }

    @Test
    void whenVersionWasTestedByAudience_thenItIsStillNewToOthers() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING, "team-a");
        pass(100);
        publish(second, STAGING);

        assertUse(null, second, LOADING, first);
        assertUse("team-a", second, AT_ONCE, first);
    }

    @Test
    void whenOnlyTimePasses_thenSnapshotStaysTheSame() {
        publish(first, STAGING);
        SdkClient sdk = new SdkClient(anonymous(), credential);
        JsonNode before = sdk.pull(null).json();
        JsonNode after = sdk.pull(null).json();

        assertThat(after.path("snapshotId")).isEqualTo(before.path("snapshotId"));
        assertThat(Instant.parse(after.path("deliveredAt").asString()))
                .isAfter(Instant.parse(before.path("deliveredAt").asString()));

        pass(1);
        assertThat(sdk.pull(null).json().path("snapshotId")).isNotEqualTo(before.path("snapshotId"));
    }

    @Test
    void whenRunsOfVersionAreOver_thenItIsNoLongerDelivered() {
        publish(first, STAGING);
        pass(100 * A_DAY);
        assertVersions(null, first);
        publish(second, STAGING);
        pass(100);
        publish(third, STAGING);
        pass(30 * A_DAY);
        assertVersions(null, third, second, first);

        pass(A_DAY);
        assertVersions(null, third, second);
        assertThat(sdk(null)
                        .load(randomId(first), randomId(second))
                        .json()
                        .path("items")
                        .size())
                .isEqualTo(1);
    }

    @Test
    void whenVersionIsNoLongerDelivered_thenRollbackWaitsForLoading() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);
        pass(100);
        publish(third, STAGING);
        pass(30 * A_DAY);
        publish(first, STAGING);
        assertUse(null, first, AT_ONCE, third);

        pass(32 * A_DAY);
        publish(second, STAGING);
        assertUse(null, second, LOADING, first);
        assertVersions(null, third, second, first);
    }

    @Test
    void whenPreviousVersionIsOld_thenItIsDeliveredAsLongAsItCanBeUsed() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING);
        pass(100 * A_DAY);

        assertVersions(null, second, first);
        publish(third, STAGING);
        assertVersions(null, third, second, first);
        pass(31 * A_DAY);
        assertVersions(null, third, second);
    }

    @Test
    void whenAudienceHasItsOwnSetting_thenItStillReceivesTheWholeEnvironment() {
        publish(first, STAGING);
        pass(100);
        publish(second, STAGING, "team-a");
        pass(100 * A_DAY);
        assertVersions("team-a", second, first);
        assertVersions("team-b", first);

        publish(third, STAGING);
        pass(31 * A_DAY);
        assertVersions("team-a", third, second, first);
        assertVersions("team-b", third, first);
    }

    @Test
    void whenSettingOfAudienceIsRemoved_thenItsVersionStaysForItsRuns() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a");
        pass(100 * A_DAY);
        remove("team-a");
        assertVersions("team-a", second, first);
        assertVersions("team-b", first);

        pass(31 * A_DAY);
        assertVersions("team-a", first);
    }

    private SdkClient sdk(String audienceId) {
        return new SdkClient(anonymous(), credential, audienceId);
    }

    private void assertVersions(String audienceId, ApiClient.Response... versions) {
        assertThat(versionIds(sdk(audienceId).pull(null).json()))
                .isEqualTo(
                        Stream.of(versions).map(FlowIntegrationTest::randomId).toList());
    }

    private void remove(String... audienceIds) {
        JsonNode setting = setting(flowId, STAGING, audienceIds);
        ApiClient.Response removed = admin.post(
                settings(flowId, STAGING) + "/" + setting.path("id").asLong() + "/remove",
                Map.of("revision", setting.path("revision").asLong()));
        assertThat(removed.status()).isEqualTo(200);
    }

    private void pass(int seconds) {
        jdbc.sql("""
                        update flow_version_delivery
                        set delivered_since = delivered_since - make_interval(secs => :seconds),
                          last_used_at = last_used_at - make_interval(secs => :seconds)
                        """).param("seconds", seconds).update();
        jdbc.sql("update flow_setting_audience set effective_at = effective_at - make_interval(secs => ?)")
                .param(seconds)
                .update();
    }

    private void assertUse(
            String audienceId, ApiClient.Response version, int seconds, ApiClient.Response previousVersion) {
        JsonNode page =
                new SdkClient(anonymous(), credential, audienceId).pull(null).json();
        JsonNode flow = page.path("flows").get(0);
        assertThat(flow.path("publishedVersionId")).isEqualTo(version.json().path("randomId"));
        if (previousVersion == null) {
            assertThat(flow.path("previousVersionId").isNull()).isTrue();
        } else {
            assertThat(flow.path("previousVersionId"))
                    .isEqualTo(previousVersion.json().path("randomId"));
        }
        Instant deliveredAt = Instant.parse(page.path("deliveredAt").asString());
        Instant effectiveAt = Instant.parse(flow.path("effectiveAt").asString());
        assertRemaining(Duration.between(deliveredAt, effectiveAt), seconds);
    }

    private static void assertSeconds(JsonNode effectiveAt, int seconds) {
        assertRemaining(Duration.between(Instant.now(), Instant.parse(effectiveAt.asString())), seconds);
    }

    // The requests themselves take a moment.
    private static void assertRemaining(Duration remaining, int seconds) {
        if (seconds == AT_ONCE) {
            assertThat(remaining).isNegative();
        } else {
            assertThat(remaining).isBetween(Duration.ofSeconds(seconds - 8L), Duration.ofSeconds(seconds));
        }
    }
}
