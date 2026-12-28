package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.entity.SettingAudience;
import io.github.prottayray.guardian.server.model.NewRuns;
import io.github.prottayray.guardian.server.model.SettingPlan;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/*
 * Decides whether a setting has to wait for its version, and what new runs use until then. Callers must hold the lock on
 * the flow, and must not have changed the setting yet.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class RolloutService {

    private final FlowSettingRepository settings;
    private final VersionDeliveryRepository deliveries;

    // Without a setting, it is about a new one.
    public SettingPlan plan(
            long flowId, long environmentId, @Nullable FlowSetting changed, PublicationState next, Instant now) {
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
        deliveries.forgetUnused(flowId, environmentId);
        FlowSetting kept = changed != null && changed.getFlowVersionId().equals(next.flowVersionId()) ? changed : null;
        Map<String, NewRuns> newRuns = findRuns(current, changed, kept, next);
        // A version that everybody already starts new runs with has nothing to wait for.
        boolean waits =
                newRuns.values().stream().anyMatch(runs -> !next.flowVersionId().equals(runs.versionId()));
        boolean goesOn = kept != null && kept.isWaiting() == waits && (!waits || hasAll(kept, newRuns.keySet()));
        handOver(current, changed, next);
        log.debug("Version {} of flow {} has to wait: {}", next.flowVersionId(), flowId, waits);
        return goesOn
                ? new SettingPlan(
                        newRuns, kept.getStart().waitingSince(), kept.getStart().startedAt())
                : new SettingPlan(newRuns, now, waits ? null : now);
    }

    /*
     * For going back to what ran before the wait. Whoever can still load it still has it, so it runs at once, also when
     * something else ran in between. After a long wait, that is no longer sure, and then it waits like any other.
     */
    public SettingPlan planReturn(
            long flowId, long environmentId, FlowSetting changed, PublicationState before, Instant now) {
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
        Map<String, NewRuns> newRuns = findRuns(current, changed, null, before);
        long versionId = before.flowVersionId();
        boolean waits = audienceIdsOf(before).stream()
                .anyMatch(audienceId -> !isRunning(newRuns.get(audienceId), versionId)
                        && !deliveries.isKept(flowId, environmentId, audienceId, versionId, now));
        handOver(current, changed, before);
        log.debug("Going back to version {} of flow {}, which has to wait: {}", versionId, flowId, waits);
        if (waits) {
            return new SettingPlan(newRuns, now, null);
        }
        Map<String, NewRuns> returned = audienceIdsOf(before).stream()
                .collect(Collectors.toMap(
                        Function.identity(),
                        audienceId -> isRunning(newRuns.get(audienceId), versionId)
                                ? newRuns.get(audienceId)
                                : NewRuns.NONE));
        return new SettingPlan(returned, now, now);
    }

    // Whether everybody in this state starts new runs with its version now.
    public boolean isRunning(long flowId, long environmentId, PublicationState state) {
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        log.debug("Looking whether version {} of flow {} runs", state.flowVersionId(), flowId);
        return audienceIdsOf(state).stream()
                .allMatch(audienceId -> isRunning(findRuns(current, null, audienceId), state.flowVersionId()));
    }

    // Call it before and after every change of a setting. What was used until now stays available to running flows.
    public void recordUse(long flowId, long environmentId, Instant now) {
        log.debug("Recording the versions of flow {} in environment {}", flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
    }

    private static List<String> audienceIdsOf(PublicationState state) {
        return state.coversWholeEnvironment() ? List.of(SettingAudience.WHOLE_ENVIRONMENT) : state.audienceIds();
    }

    private static boolean isRunning(NewRuns runs, long versionId) {
        return Long.valueOf(versionId).equals(runs.versionId());
    }

    /*
     * An audience whose setting becomes one for the whole environment goes on with its version. Otherwise, the flow would
     * stop for it until all others have the new one.
     */
    private static Map<String, NewRuns> findRuns(
            List<FlowSetting> current,
            @Nullable FlowSetting changed,
            @Nullable FlowSetting kept,
            PublicationState next) {
        Map<String, NewRuns> newRuns = new HashMap<>();
        audienceIdsOf(next).forEach(audienceId -> newRuns.put(audienceId, findRuns(current, kept, audienceId)));
        if (changed != null && next.coversWholeEnvironment()) {
            Long ofEverybody = newRuns.get(SettingAudience.WHOLE_ENVIRONMENT).versionId();
            for (SettingAudience audience : changed.getAudiences()) {
                NewRuns runs = findRuns(current, kept, audience.audienceId());
                if (runs.versionId() != null && !runs.versionId().equals(ofEverybody)) {
                    newRuns.put(audience.audienceId(), runs);
                }
            }
        }
        return newRuns;
    }

    /*
     * Until its start, a setting for the whole environment can have audiences that another setting is for now. They leave
     * before the new rows are written, because an audience can only be in one setting.
     */
    private void handOver(List<FlowSetting> current, @Nullable FlowSetting changed, PublicationState next) {
        long changedSettings = current.stream()
                .filter(setting -> changed == null || !setting.getId().equals(changed.getId()))
                .filter(setting -> setting.getAudiences()
                        .removeIf(audience -> next.audienceIds().contains(audience.audienceId())))
                .count();
        if (changedSettings > 0) {
            settings.flush();
        }
    }

    private static NewRuns findRuns(List<FlowSetting> settings, @Nullable FlowSetting kept, String audienceId) {
        return Optional.ofNullable(kept)
                .flatMap(setting -> setting.findKeptRuns(audienceId))
                .or(() -> findCurrent(settings, audienceId))
                .or(() -> findCurrent(settings, SettingAudience.WHOLE_ENVIRONMENT))
                .orElse(NewRuns.NONE);
    }

    // Nothing runs while the flow is off. So a new version does not bring back the one from before.
    private static Optional<NewRuns> findCurrent(List<FlowSetting> settings, String audienceId) {
        return settings.stream()
                .flatMap(setting ->
                        setting.findNewRuns(audienceId).map(runs -> setting.isEnabled() ? runs : NewRuns.NONE).stream())
                .findFirst();
    }

    private static boolean hasAll(FlowSetting setting, Collection<String> audienceIds) {
        return audienceIds.stream()
                .allMatch(audienceId -> setting.findNewRuns(audienceId).isPresent());
    }
}
