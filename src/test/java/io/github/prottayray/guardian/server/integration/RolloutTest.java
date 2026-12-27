package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import io.github.prottayray.guardian.server.support.StartIntegrationTest;
import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

// How long versions stay available after new runs stopped using them. Time passes by moving what is stored into the
// past.
class RolloutTest extends StartIntegrationTest {

    // The longest way through the flow takes 55 minutes. A day more is for instances without a connection.
    private static final int LONGEST_RUN = 55 * 60;
    private static final int A_DAY = 86_400;

    @Test
    void whenOnlyTimePasses_thenSnapshotStaysTheSame() {
        publish(first, STAGING);
        SdkClient sdk = sdk(null);
        JsonNode before = sdk.pull(null).json();
        JsonNode after = sdk.pull(null).json();

        assertThat(after.path("snapshotId")).isEqualTo(before.path("snapshotId"));
        assertThat(Instant.parse(after.path("deliveredAt").asString()))
                .isAfter(Instant.parse(before.path("deliveredAt").asString()));
    }

    @Test
    void whenRunsOfVersionAreOver_thenItIsNoLongerDelivered() {
        publish(first, STAGING);
        pass(100 * A_DAY);
        assertVersions(null, first);
        publish(second, STAGING);
        publish(third, STAGING);
        pass(A_DAY + LONGEST_RUN - 60);
        assertVersions(null, third, second, first);

        // The second one is what an instance falls back to that cannot use the third.
        pass(120);
        assertVersions(null, third, second);
        assertThat(sdk(null)
                        .load(randomId(first), randomId(second))
                        .json()
                        .path("items")
                        .size())
                .isEqualTo(1);
    }

    @Test
    void whenVersionNeverStarted_thenItGoesAsSoonAsItIsReplaced() {
        publish(first, STAGING);
        instance("a");
        publish(second, STAGING);
        assertVersions(null, second, first);
        publish(third, STAGING);

        assertVersions(null, third, first);
    }

    @Test
    void whenRunCanTakeForEver_thenVersionStaysForThirtyDaysMore() {
        ApiClient.Response endless = finalizeNextVersion(
                flowId,
                BookingFlow.withConnector(BookingFlow.graph(serviceId), BookingFlow.PROCESS, BookingFlow.INITIATE));
        publish(endless, STAGING);
        publish(first, STAGING);
        publish(second, STAGING);
        pass(30 * A_DAY);
        assertVersions(null, endless, second, first);

        pass(A_DAY + 60);
        assertVersions(null, second, first);
    }

    @Test
    void whenAudienceHasItsOwnSetting_thenItStillReceivesTheWholeEnvironment() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a");
        pass(100 * A_DAY);
        assertVersions("team-a", second, first);
        assertVersions("team-b", first);
        assertUse(sdk("team-a").pull(null).json().path("flows").get(0), second, null, first);
        assertUse(sdk("team-b").pull(null).json().path("flows").get(0), first, null, null);
    }

    @Test
    void whenSettingOfAudienceIsRemoved_thenItsVersionStaysForItsRuns() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a");
        pass(100 * A_DAY);
        assertThat(post(admin, "remove", "team-a").status()).isEqualTo(200);
        assertVersions("team-a", second, first);
        assertVersions("team-b", first);

        pass(A_DAY + LONGEST_RUN + 60);
        assertVersions("team-a", first);
    }

    private SdkClient sdk(String audienceId) {
        return new SdkClient(anonymous(), credential, audienceId).as("reader");
    }

    private void assertVersions(String audienceId, ApiClient.Response... versions) {
        assertThat(versionIds(sdk(audienceId).pull(null).json()))
                .isEqualTo(
                        Stream.of(versions).map(FlowIntegrationTest::randomId).toList());
        // It only looked, so no version waits for it.
        redis.delete("SDK:INSTANCES:{" + serviceId + ":" + STAGING + "}");
    }

    private void pass(int seconds) {
        jdbc.sql("update flow_version_delivery set kept_until = kept_until - make_interval(secs => ?)")
                .param(seconds)
                .update();
    }
}
