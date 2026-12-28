package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.SettingAudience;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.KnownFlow;
import io.github.prottayray.guardian.server.model.NewRuns;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.VersionReference;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.InstanceStateRepository;
import io.github.prottayray.guardian.server.repository.SdkInstanceRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Finds the connected instances that a setting is for, and what they know and say about it.
@Slf4j
@Service
@RequiredArgsConstructor
public class AffectedInstanceService {

    private final SdkInstanceService instances;
    private final SdkInstanceRepository snapshots;
    private final InstanceStateRepository states;
    private final FlowVersionRepository versions;

    public List<SdkInstance> find(ServiceEnvironment place, List<FlowSetting> settings, FlowSetting setting) {
        return select(instances.findConnected(place), settings, setting);
    }

    public List<SdkInstance> select(List<SdkInstance> connected, List<FlowSetting> settings, FlowSetting setting) {
        return connected.stream()
                // By the ID, because both can come from different queries.
                .filter(instance -> Optional.ofNullable(findSetting(settings, instance))
                        .map(FlowSetting::getId)
                        .filter(setting.getId()::equals)
                        .isPresent())
                .toList();
    }

    // For a setting that somebody plans. One for the whole environment changes nothing for an audience with its own.
    public List<SdkInstance> findPlanned(
            ServiceEnvironment place, List<FlowSetting> settings, Collection<String> audienceIds) {
        Set<String> withOwnSetting = settings.stream()
                .flatMap(setting -> setting.getState().audienceIds().stream())
                .collect(Collectors.toSet());
        return instances.findConnected(place).stream()
                .filter(instance -> audienceIds.isEmpty()
                        ? instance.audienceId() == null || !withOwnSetting.contains(instance.audienceId())
                        : instance.audienceId() != null && audienceIds.contains(instance.audienceId()))
                .toList();
    }

    public List<InstanceState> findStates(ServiceEnvironment place, List<SdkInstance> found) {
        List<InstanceState> reported =
                states.find(place, found.stream().map(SdkInstance::id).toList());
        log.debug("{} of {} instances of {} told their state", reported.size(), found.size(), place);
        return reported;
    }

    public int countMonitoring(long flowId, List<InstanceState> reported) {
        Map<UUID, Long> flowIds = findMonitoredFlowIds(reported);
        return (int) reported.stream()
                .filter(state ->
                        state.monitoredVersionIds().stream().map(flowIds::get).anyMatch(Long.valueOf(flowId)::equals))
                .count();
    }

    // By the random IDs of the versions that instances only monitor, by their own configuration.
    public Map<UUID, Long> findMonitoredFlowIds(Collection<InstanceState> states) {
        Set<UUID> versionIds = states.stream()
                .flatMap(state -> state.monitoredVersionIds().stream())
                .collect(Collectors.toSet());
        return versionIds.isEmpty()
                ? Map.of()
                : versions.findReferences(versionIds).stream()
                        .collect(Collectors.toMap(VersionReference::randomId, VersionReference::flowId));
    }

    // An audience without its own setting has the one of the whole environment.
    private static FlowSetting findSetting(List<FlowSetting> settings, SdkInstance instance) {
        String audienceId = Objects.requireNonNullElse(instance.audienceId(), SettingAudience.WHOLE_ENVIRONMENT);
        return findSetting(settings, audienceId, findSetting(settings, SettingAudience.WHOLE_ENVIRONMENT, null));
    }

    private static FlowSetting findSetting(List<FlowSetting> settings, String audienceId, FlowSetting otherwise) {
        return settings.stream()
                .filter(setting -> setting.getAudiences().stream()
                        .anyMatch(audience -> audience.audienceId().equals(audienceId)))
                .findFirst()
                .orElse(otherwise);
    }

    public int countUpdated(FlowSetting setting, FlowVersion version, List<SdkInstance> affected) {
        Set<String> snapshotIds = affected.stream()
                .map(SdkInstance::snapshotId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, List<KnownFlow>> known = snapshots.findSnapshots(snapshotIds);
        return (int) affected.stream()
                .filter(instance -> instance.snapshotId() != null)
                .filter(instance -> known.getOrDefault(instance.snapshotId(), List.of()).stream()
                        .anyMatch(flow -> isUpToDate(flow, setting, version, instance.audienceId())))
                .count();
    }

    private static boolean isUpToDate(
            KnownFlow flow, FlowSetting setting, FlowVersion version, @Nullable String audienceId) {
        UUID versionId = version.getRandomId();
        // The audience of an instance may have no setting of its own.
        EnforcementMode mode = setting.findNewRuns(
                        Objects.requireNonNullElse(audienceId, SettingAudience.WHOLE_ENVIRONMENT))
                .or(() -> setting.findNewRuns(SettingAudience.WHOLE_ENVIRONMENT))
                .map(NewRuns::mode)
                .orElse(setting.getEnforcementMode());
        boolean hasVersion = versionId.equals(flow.publishedVersionId())
                || setting.isWaiting() && versionId.equals(flow.nextVersionId());
        return flow.flowId() == setting.getFlowId()
                && hasVersion
                && flow.enabled() == setting.isEnabled()
                && flow.enforcementMode() == mode;
    }
}
