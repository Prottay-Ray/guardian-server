package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.RunningInstance;
import io.github.prottayray.guardian.server.support.StartIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

// What people do while a version waits: start it anyway, or cancel it.
class VersionCancelTest extends StartIntegrationTest {

    @Test
    void whenPersonStartsVersionAnyway_thenItRunsWithoutTheMissingInstance() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);

        assertThat(post(admin, "start").status()).isEqualTo(200);

        assertUse(instance.flow(), second, null, first);
        assertThat(actions()).first().isEqualTo("VERSION_STARTED_ANYWAY");
        assertThat(post(admin, "start").status()).isEqualTo(200);
        assertThat(actions().stream().filter("VERSION_STARTED_ANYWAY"::equals)).hasSize(1);
    }

    @Test
    void whenCancelledAfterAnInstanceHasIt_thenRunningVersionGoesOn() {
        publish(first, STAGING);
        RunningInstance a = instance("a");
        instance("b");
        publish(second, STAGING);
        a.load();
        assertThat(rollout().path("cancelRestores").path("version").asInt()).isEqualTo(1);

        ApiClient.Response cancelled = post(admin, "cancel");

        assertThat(cancelled.status()).isEqualTo(200);
        assertThat(setting(flowId, STAGING).path("version").asInt()).isEqualTo(1);
        assertThat(start().path("state").asString()).isEqualTo("STARTED");
        assertUse(a.flow(), first, null, null);
        assertThat(actions()).first().isEqualTo("PUBLICATION_CANCELLED");
        JsonNode entry = admin.get("/api/v1/flows/" + flowId + "/publications")
                .json()
                .path("items")
                .get(0);
        assertThat(entry.path("before").path("version").asInt()).isEqualTo(2);
        assertThat(entry.path("after").path("version").asInt()).isEqualTo(1);
    }

    @Test
    void whenFirstVersionIsCancelled_thenSettingGoes() {
        RunningInstance instance = instance("a");
        publish(first, STAGING);
        assertThat(rollout().path("cancelRestores").isNull()).isTrue();

        assertThat(post(admin, "cancel").status()).isEqualTo(200);

        assertThat(setting(flowId, STAGING)).isNull();
        instance.ask();
        assertThat(count("flow_setting")).isZero();
    }

    @Test
    void whenTwoVersionsWereCancelled_thenTheOneThatRanIsBack() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        publish(third, STAGING);

        post(admin, "cancel");

        assertUse(instance.flow(), first, null, null);
    }

    @Test
    void whenModeOfTheCancelledVersionWasOther_thenTheOneFromBeforeIsBack() {
        publish(first, STAGING);
        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "ENFORCE"));
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        assertThat(instance.flow().path("enforcementMode").asString()).isEqualTo("MONITOR");

        post(admin, "cancel");

        assertThat(instance.flow().path("enforcementMode").asString()).isEqualTo("ENFORCE");
    }

    @Test
    void whenFlowWasMadeLessStrictWhileVersionWaited_thenCancellingKeepsThat() {
        publish(first, STAGING);
        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "ENFORCE"));
        RunningInstance instance = instance("a");
        change(
                flowId,
                setting(flowId, STAGING),
                Map.of("versionId", second.json().path("id"), "enforcementMode", "ENFORCE"));
        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "MONITOR"));
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));

        post(admin, "cancel");

        JsonNode flow = instance.flow();
        assertUse(flow, first, null, null);
        assertThat(flow.path("enforcementMode").asString()).isEqualTo("MONITOR");
        assertThat(flow.path("enabled").asBoolean()).isFalse();
    }

    @Test
    void whenVersionHasStarted_thenItCannotBeCancelled() {
        publish(first, STAGING);

        ApiClient.Response refused = post(admin, "cancel");

        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.code()).isEqualTo("ALREADY_STARTED");
    }

    @Test
    void whenAudienceWasAddedAndCancelled_thenItUsesTheWholeEnvironmentAgain() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a");
        RunningInstance a = instance("a", "team-a");
        RunningInstance b = instance("b", "team-b");
        a.load();
        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("audienceIds", List.of("team-a", "team-b")));

        post(admin, "cancel", "team-a", "team-b");

        assertUse(a.flow(), second, null, first);
        assertUse(b.flow(), first, null, null);
    }

    @Test
    void whenNobodyCanLoadTheEarlierVersionAnyMore_thenItWaitsAfterCancelling() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        replaceWithThirdAfterSwitchingOff();
        jdbc.sql("update flow_version_delivery set kept_until = kept_until - interval '3 days'")
                .update();
        instance.load();

        assertThat(post(admin, "cancel").status()).isEqualTo(200);
        assertUse(instance.flow(), null, first, null);
        assertThat(rollout().path("cancelRestores").path("version").asInt()).isEqualTo(3);

        instance.load();
        assertStarts();
        assertUse(instance.flow(), first, null, null);
    }

    @Test
    void whenServiceOfTheEarlierVersionIsInactive_thenCancellingDoesNotBringItBack() {
        long payment = createService("payment");
        ApiClient.Response both = finalizeNextVersion(
                flowId,
                BookingFlow.withStage(
                        BookingFlow.graph(serviceId),
                        BookingFlow.COMPLETE,
                        stage -> BookingFlow.withService(stage, payment)));
        publish(both, STAGING);
        instance("a");
        publish(second, STAGING);
        replaceWithThirdAfterSwitchingOff();
        assertThat(admin.patch("/api/v1/services/" + payment, Map.of("status", "INACTIVE", "evenIfDelivered", true))
                        .status())
                .isEqualTo(200);

        ApiClient.Response refused = post(admin, "cancel");

        assertThat(refused.code()).isEqualTo("FLOW_INVALID");
        assertThat(setting(flowId, STAGING).path("version").asInt()).isEqualTo(3);
    }

    @Test
    void whenSettingWasExtendedToEverybody_thenCancellingGoesBackToItsAudience() {
        publish(first, STAGING, "team-a");
        RunningInstance a = instance("a", "team-a");
        instance("b");
        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("audienceIds", List.of()));

        assertThat(post(admin, "cancel").status()).isEqualTo(200);

        assertUse(a.flow(), first, null, null);
        assertThat(start("team-a").path("state").asString()).isEqualTo("STARTED");
    }

    // Then the first version neither runs nor waits, but cancelling still goes back to it.
    private void replaceWithThirdAfterSwitchingOff() {
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        change(
                flowId,
                setting(flowId, STAGING),
                Map.of("enabled", true, "versionId", third.json().path("id")));
    }

    @Test
    void whenPersonMayNotPublish_thenNeitherStartNorCancel() {
        publish(first, STAGING);
        instance("a");
        publish(second, STAGING);
        ApiClient viewer = signedInAs("VIEWER");

        assertThat(post(viewer, "start").status()).isEqualTo(403);
        assertThat(post(viewer, "cancel").status()).isEqualTo(403);
    }

    @Test
    void whenEnvironmentIsProtected_thenEditorCanNeitherStartNorCancel() {
        publish(first, STAGING);
        instance("a");
        publish(second, STAGING);
        assertThat(admin.patch("/api/v1/environments/" + STAGING, Map.of("protected", true))
                        .status())
                .isEqualTo(200);
        ApiClient editor = signedInAs("EDITOR");

        assertThat(post(editor, "start").status()).isEqualTo(403);
        assertThat(post(editor, "cancel").status()).isEqualTo(403);
        assertThat(post(admin, "cancel").status()).isEqualTo(200);
    }

    @Test
    void whenPersonIsNoAdministrator_thenRolloutNamesNoInstance() {
        publish(first, STAGING);
        instance("secret-host");
        publish(second, STAGING);

        String rollout = signedInAs("VIEWER")
                .get("/api/v1/flows/" + flowId + "/environments/" + STAGING + "/rollout")
                .text();

        assertThat(rollout).contains("NOT_CONFIRMED").doesNotContain("secret-host");
    }
}
