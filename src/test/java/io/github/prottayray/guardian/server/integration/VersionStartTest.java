package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.model.SettingReadiness;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.InstanceReportRepository;
import io.github.prottayray.guardian.server.repository.ListeningRepository;
import io.github.prottayray.guardian.server.repository.SdkInstanceRepository;
import io.github.prottayray.guardian.server.service.AffectedInstanceService;
import io.github.prottayray.guardian.server.service.RedisOutageService;
import io.github.prottayray.guardian.server.service.RunningVersionService;
import io.github.prottayray.guardian.server.service.VersionReadinessService;
import io.github.prottayray.guardian.server.service.VersionStartService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.Outage;
import io.github.prottayray.guardian.server.support.RedisServer;
import io.github.prottayray.guardian.server.support.RunningInstance;
import io.github.prottayray.guardian.server.support.SdkClient;
import io.github.prottayray.guardian.server.support.StartIntegrationTest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

// When a version starts, and what new runs use until then.
class VersionStartTest extends StartIntegrationTest {

    @Autowired
    private VersionStartService starts;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private FlowSettingRepository settings;

    @Autowired
    private RunningVersionService runningVersions;

    @Autowired
    private AffectedInstanceService affectedInstances;

    @Autowired
    private InstanceReportRepository reports;

    @Autowired
    private SdkInstanceRepository instances;

    @Autowired
    private ListeningRepository listening;

    @Autowired
    private RedisOutageService outages;

    @Autowired
    private StringRedisTemplate serverRedis;

    @Test
    void whenNobodyIsConnected_thenVersionStartsAtOnce() {
        JsonNode setting = publish(first, STAGING).json().path("settings").get(0);

        assertThat(setting.path("start").path("state").asString()).isEqualTo("STARTED");
        assertUse(instance("a").flow(), first, null, null);
    }

    @Test
    void whenFirstVersionWaits_thenFlowDoesNotRunUntilInstanceHasIt() {
        RunningInstance instance = instance("a");
        publish(first, STAGING);

        assertWaits();
        assertUse(instance.flow(), null, first, null);
        assertThat(start().path("newRuns").get(0).path("versionId").isNull()).isTrue();

        instance.load();
        long revision = setting(flowId, STAGING).path("revision").asLong();
        assertStarts();
        assertUse(instance.flow(), first, null, null);
        assertThat(setting(flowId, STAGING).path("revision").asLong()).isEqualTo(revision);
    }

    @Test
    void whenOneOfTwoInstancesIsMissing_thenBothUseTheVersionFromBefore() {
        publish(first, STAGING);
        RunningInstance a = instance("a");
        RunningInstance b = instance("b");
        publish(second, STAGING);
        a.load();

        assertWaits();
        assertUse(a.flow(), first, second, null);
        assertUse(b.flow(), first, second, null);
        JsonNode service = rollout().path("services").get(0);
        assertThat(service.path("connectedInstances").asInt()).isEqualTo(2);
        assertThat(service.path("readyInstances").asInt()).isEqualTo(1);
        assertThat(service.path("missing").toString())
                .isEqualTo("[{\"reason\":\"NOT_CONFIRMED\",\"instances\":1,\"instanceIds\":[\"b\"]}]");

        b.load();
        assertStarts();
        assertUse(a.flow(), second, null, first);
        JsonNode event = admin.get("/api/v1/audit-events?action=VERSION_STARTED")
                .json()
                .path("items")
                .get(0);
        assertThat(event.path("actorType").asString()).isEqualTo("SYSTEM");
        assertThat(event.path("systemPart").asString()).isEqualTo("VERSION_START");
        assertThat(event.path("version").asInt()).isEqualTo(2);
    }

    @Test
    void whenInstanceHasVersionButDidNotSayThatItCanUseIt_thenVersionWaits() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        instance.confirm();

        assertWaits();
        assertMissing("NOT_REPORTED");
    }

    @Test
    void whenInstanceCannotUseVersion_thenVersionWaitsAndSaysWhy() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        instance.ask();
        instance.report("RULE_UNKNOWN");

        assertWaits();
        assertMissing("RULE_UNKNOWN");
    }

    @Test
    void whenInstanceHasNoServerSideStorage_thenVersionThatNeedsItWaits() {
        RunningInstance instance = instance("a").withoutStorage();
        publish(first, STAGING);
        instance.load();

        assertWaits();
        assertMissing("SERVER_STORAGE_MISSING");
    }

    @Test
    void whenAnotherServiceIsMissing_thenVersionWaitsForItToo() {
        long payment = createService("payment");
        ApiClient.Response both = finalizeNextVersion(
                flowId,
                BookingFlow.withStage(
                        BookingFlow.graph(serviceId),
                        BookingFlow.COMPLETE,
                        stage -> BookingFlow.withService(stage, payment)));
        RunningInstance booking = instance("a");
        RunningInstance other = new RunningInstance(new SdkClient(anonymous(), issue(payment)).as("p"));
        publish(both, STAGING);
        booking.load();
        assertWaits();

        other.load();
        assertStarts();
    }

    @Test
    void whenAllInstancesHaveTheEarlierVersion_thenGoingBackIsImmediate() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        instance.load();
        assertStarts();
        instance.load();

        JsonNode answer = publish(first, STAGING).json().path("settings").get(0);

        assertThat(answer.path("start").path("state").asString()).isEqualTo("STARTED");
        assertUse(instance.flow(), first, null, second);
    }

    @Test
    void whenAnotherVersionIsPublishedWhileOneWaits_thenTheOneThatWaitedNeverRuns() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        publish(third, STAGING);
        assertUse(instance.flow(), first, third, null);

        instance.load();
        assertStarts();
        assertUse(instance.flow(), third, null, first);
    }

    @Test
    void whenGoingBackWhileVersionWaits_thenRunningVersionJustGoesOn() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        publish(first, STAGING);

        assertThat(start().path("state").asString()).isEqualTo("STARTED");
        assertUse(instance.flow(), first, null, null);
    }

    @Test
    void whenInstanceGoesAway_thenVersionStartsWithoutItAndSaysSo() {
        publish(first, STAGING);
        RunningInstance a = instance("a");
        instance("b");
        publish(second, STAGING);
        a.load();
        assertWaits();

        // Its last request was after the version was published.
        jdbc.sql("update flow_setting set waiting_since = now() - interval '3 minutes'")
                .update();
        moveBack("b", Duration.ofSeconds(100));

        assertStarts();
        JsonNode service = rollout().path("services").get(0);
        assertThat(service.path("lostInstances").asInt()).isEqualTo(1);
        assertThat(service.path("lostInstanceIds").toString()).isEqualTo("[\"b\"]");
    }

    @Test
    void whenInstanceStartsWhileVersionWaits_thenVersionWaitsForItToo() {
        publish(first, STAGING);
        RunningInstance a = instance("a");
        publish(second, STAGING);
        RunningInstance late = instance("late");
        a.load();
        assertWaits();

        late.load();
        assertStarts();
    }

    @Test
    void whenModeChangesWithVersion_thenTheLessStrictOneAppliesUntilTheStart() {
        publish(first, STAGING);
        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "ENFORCE"));
        RunningInstance instance = instance("a");
        change(flowId, setting(flowId, STAGING), next(second, "MONITOR"));
        assertThat(mode(instance)).isEqualTo("MONITOR");
        assertThat(start().at("/newRuns/0/enforcementMode").asString()).isEqualTo("MONITOR");
        instance.load();
        assertStarts();

        change(flowId, setting(flowId, STAGING), next(third, "ENFORCE"));
        assertThat(mode(instance)).isEqualTo("MONITOR");
        assertThat(start().at("/newRuns/0/enforcementMode").asString()).isEqualTo("MONITOR");
        instance.load();
        assertStarts();
        assertThat(mode(instance)).isEqualTo("ENFORCE");
    }

    @Test
    void whenModeOrSwitchChangesAlone_thenItAppliesAtOnce() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "ENFORCE"));
        assertThat(mode(instance)).isEqualTo("ENFORCE");
        publish(second, STAGING);
        String since = start().path("waitingSince").asString();

        change(flowId, setting(flowId, STAGING), Map.of("enforcementMode", "CONTEXT_ONLY"));
        assertThat(mode(instance)).isEqualTo("CONTEXT_ONLY");
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        assertThat(instance.flow().path("enabled").asBoolean()).isFalse();
        assertUse(instance.flow(), first, second, null);
        assertThat(start().path("waitingSince").asString()).isEqualTo(since);
    }

    @Test
    void whenFlowWasOff_thenNewVersionDoesNotBringBackTheOneFromBefore() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        publish(second, STAGING);

        assertUse(instance.flow(), null, second, null);
    }

    @Test
    void whenSettingHasTwoAudiences_thenBothStartTogether() {
        publish(first, STAGING);
        RunningInstance a = instance("a", "team-a");
        RunningInstance b = instance("b", "team-b");
        RunningInstance other = instance("c");
        publish(second, STAGING, "team-a", "team-b");
        a.load();
        assertWaits("team-a", "team-b");
        assertUse(a.flow(), first, second, null);
        assertUse(other.flow(), first, null, null);

        b.load();
        assertStarts("team-a", "team-b");
        assertUse(a.flow(), second, null, first);
        assertUse(other.flow(), first, null, null);
    }

    @Test
    void whenAudienceJoinsRunningSetting_thenTheOthersKeepTheirVersion() {
        publish(first, STAGING);
        publish(second, STAGING, "team-a");
        RunningInstance a = instance("a", "team-a");
        RunningInstance b = instance("b", "team-b");
        a.load();
        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("audienceIds", List.of("team-a", "team-b")));

        assertWaits("team-a", "team-b");
        assertUse(a.flow(), second, null, first);
        assertUse(b.flow(), first, second, null);
    }

    @Test
    void whenVersionWaitsForLongerThanFiveMinutes_thenItIsLateAndStillStarts() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        assertThat(start().path("late").asBoolean()).isFalse();
        jdbc.sql("update flow_setting set waiting_since = now() - interval '6 minutes'")
                .update();

        assertThat(start().path("late").asBoolean()).isTrue();
        assertWaits();
        instance.load();
        assertStarts();
    }

    @Test
    void whenServerDoesNotKnowTheInstancesYet_thenVersionWaitsButCanBeStarted() {
        listenSince(Instant.now());
        publish(first, STAGING);

        assertWaits();
        assertThat(rollout().path("instancesKnown").asBoolean()).isFalse();
        assertThat(post(admin, "start").status()).isEqualTo(200);
        assertUse(instance("a").flow(), first, null, null);
    }

    @Test
    void whenRedisDoesNotAnswer_thenVersionWaitsAndStartsAfterwards() {
        publish(first, STAGING);
        RunningInstance instance = instance("a");
        publish(second, STAGING);
        instance.load();
        jdbc.sql("update flow_setting set started_at = null").update();

        boolean started = Outage.of(RedisServer.container(), () -> waiting.startReady(flowId, STAGING));

        assertThat(started).isFalse();
        waitForRedis();
        assertStarts();
    }

    @Test
    void whenManyServersStartVersion_thenItStartsOnce() {
        SettingReference setting = waitingSetting();

        long started = IntStream.range(0, 16)
                .parallel()
                .filter(index -> starts.startReady(setting, 1))
                .count();

        assertThat(started).isLessThanOrEqualTo(1);
        assertThat(starts.startReady(setting, 1)).isEqualTo(started == 0);
        assertThat(actions().stream().filter("VERSION_STARTED"::equals)).hasSize(2);
    }

    @Test
    void whenSomebodyChangesTheFlow_thenStartDoesNotWaitAndSdksAreAnswered() {
        SettingReference setting = waitingSetting();
        RunningInstance instance = instance("b");

        Boolean started = new TransactionTemplate(transactions).execute(status -> {
            jdbc.sql("select id from flow where id = ? for update")
                    .param(flowId)
                    .query(Long.class)
                    .single();
            instance.ask();
            return CompletableFuture.supplyAsync(() -> starts.startReady(setting, 1))
                    .orTimeout(2, TimeUnit.SECONDS)
                    .join();
        });

        assertThat(started).isFalse();
    }

    @Test
    void whenSettingChangedSinceTheCheck_thenVersionDoesNotStart() {
        SettingReference setting = waitingSetting();
        publish(third, STAGING);

        assertThat(starts.startReady(setting, 1)).isFalse();
        assertThat(start().path("state").asString()).isEqualTo("WAITING");
    }

    @Test
    void whenSettingIsExtendedToEverybody_thenItsAudienceKeepsItsVersionUntilTheStart() {
        publish(first, STAGING, "team-a");
        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("enforcementMode", "ENFORCE"));
        RunningInstance a = instance("a", "team-a");
        RunningInstance other = instance("b");
        a.load();

        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("audienceIds", List.of()));
        assertUse(a.flow(), first, null, null);
        assertThat(mode(a)).isEqualTo("ENFORCE");
        assertUse(other.flow(), null, first, null);
        assertThat(start().path("newRuns").toString())
                .contains("\"audienceIds\":[],\"versionId\":null", "\"audienceIds\":[\"team-a\"],\"versionId\":1");
        change(flowId, setting(flowId, STAGING), next(second, "ENFORCE"));
        assertUse(a.flow(), first, second, null);
        assertThat(mode(a)).isEqualTo("ENFORCE");
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        change(flowId, setting(flowId, STAGING), Map.of("enabled", true));
        assertUse(a.flow(), first, second, null);

        a.load();
        assertWaits();
        other.load();
        assertStarts();
        assertUse(a.flow(), second, null, null);
        assertUse(other.flow(), second, null, null);
        assertThat(count("flow_setting_audience")).isEqualTo(1);
    }

    @Test
    void whenAudienceGetsItsOwnSettingAgainWhileTheOthersWait_thenItGoesOnToo() {
        publish(first, STAGING, "team-a");
        RunningInstance a = instance("a", "team-a");
        instance("b");
        change(flowId, setting(flowId, STAGING, "team-a"), Map.of("audienceIds", List.of()));

        assertThat(publish(second, STAGING, "team-a").status()).isEqualTo(201);

        assertUse(a.flow(), first, second, null);
        a.load();
        assertStarts("team-a");
        assertUse(a.flow(), second, null, first);
        assertWaits();
    }

    @Test
    void whenFlowIsArchivedWhileVersionWaits_thenItOnlyGoesOnAfterItIsRestored() {
        SettingReference setting = waitingSetting();
        change(flowId, setting(flowId, STAGING), Map.of("enabled", false));
        changeStatus("ARCHIVED");
        instance("a").load();

        assertThat(settings.findWaiting()).isEmpty();
        assertThat(starts.startReady(setting, 2)).isFalse();
        assertWaits();

        changeStatus("ACTIVE");
        assertStarts();
    }

    @Test
    void whenRedisLosesItsDataDuringTheCheck_thenVersionIsNotReady() {
        waitingSetting();
        ListeningRepository listeningUntilTheLoss = new ListeningRepository(serverRedis) {
            @Override
            public Instant renew(Instant now) {
                Instant since = super.renew(now);
                redis.delete(redis.keys("SDK:*"));
                return since;
            }
        };

        assertThat(isReady(listeningUntilTheLoss, Clock.systemUTC())).isFalse();
        assertThat(isReady(listening, Clock.systemUTC())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {-30, -5, 5, 30})
    void whenClocksOfServersDiffer_thenNoInstanceIsMissed(int seconds) {
        waitingSetting();
        Clock other = Clock.offset(Clock.systemUTC(), Duration.ofSeconds(seconds));
        assertThat(isReady(listening, other)).isFalse();

        redis.delete(redis.keys("SDK:*"));
        assertThat(isReady(listening, other)).isFalse();
        assertThat(isReady(listening, Clock.systemUTC())).isFalse();
    }

    private boolean isReady(ListeningRepository heard, Clock clock) {
        List<FlowSetting> waiting = settings.findWaiting();
        return new VersionReadinessService(
                        runningVersions, affectedInstances, reports, instances, heard, outages, clock)
                .find(waiting, waiting).orElseThrow().values().stream().allMatch(SettingReadiness::isReady);
    }

    private void changeStatus(String status) {
        assertThat(admin.patch("/api/v1/flows/" + flowId, Map.of("status", status))
                        .status())
                .isEqualTo(200);
    }

    private SettingReference waitingSetting() {
        publish(first, STAGING);
        instance("a");
        publish(second, STAGING);
        return new SettingReference(
                flowId, STAGING, setting(flowId, STAGING).path("id").asLong());
    }

    private void assertMissing(String reason) {
        JsonNode missing = rollout().path("services").get(0).path("missing");
        assertThat(missing.size()).isEqualTo(1);
        assertThat(missing.get(0).path("reason").asString()).isEqualTo(reason);
    }

    private static Map<String, Object> next(ApiClient.Response version, String mode) {
        return Map.of("versionId", version.json().path("id"), "enforcementMode", mode);
    }

    private static String mode(RunningInstance instance) {
        return instance.flow().path("enforcementMode").asString();
    }
}
