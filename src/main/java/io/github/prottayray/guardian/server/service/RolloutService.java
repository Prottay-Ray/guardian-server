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
        List<String> audienceIds = audienceIdsOf(next);
        FlowSetting kept = changed != null && changed.getFlowVersionId().equals(next.flowVersionId()) ? changed : null;
        Map<String, NewRuns> newRuns = audienceIds.stream()
                .collect(Collectors.toMap(Function.identity(), audienceId -> findRuns(current, kept, audienceId)));
        // A version that everybody already starts new runs with has nothing to wait for.
        boolean waits =
                newRuns.values().stream().anyMatch(runs -> !next.flowVersionId().equals(runs.versionId()));
        boolean goesOn = kept != null && kept.isWaiting() == waits && (!waits || hasAll(kept, audienceIds));
        log.debug("Version {} of flow {} has to wait: {}", next.flowVersionId(), flowId, waits);
        return goesOn
                ? new SettingPlan(
                        newRuns, kept.getStart().waitingSince(), kept.getStart().startedAt())
                : new SettingPlan(newRuns, now, waits ? null : now);
    }

    /*
     * For going back to what ran before the wait. Whoever had it still has it, so nothing waits again. It has to run at
     * once also when something else ran in between, because it is what the cancelled version replaced.
     */
    public SettingPlan planReturn(long flowId, long environmentId, PublicationState before, Instant now) {
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
        log.debug("Going back to version {} of flow {}", before.flowVersionId(), flowId);
        Map<String, NewRuns> newRuns = audienceIdsOf(before).stream()
                .collect(Collectors.toMap(Function.identity(), audienceId -> {
                    NewRuns runs = findRuns(current, null, audienceId);
                    return before.flowVersionId().equals(runs.versionId()) ? runs : NewRuns.NONE;
                }));
        return new SettingPlan(newRuns, now, now);
    }

    // Call it before and after every change of a setting. What was used until now stays available to running flows.
    public void recordUse(long flowId, long environmentId, Instant now) {
        log.debug("Recording the versions of flow {} in environment {}", flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
    }

    private static List<String> audienceIdsOf(PublicationState state) {
        return state.coversWholeEnvironment() ? List.of(SettingAudience.WHOLE_ENVIRONMENT) : state.audienceIds();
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
