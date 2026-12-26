package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.SettingAudience;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.KnownFlow;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.SdkInstanceRepository;
import io.github.prottayray.guardian.server.responsedto.FlowRolloutResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceRolloutResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Says how far a change of a flow has reached the running services.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FlowRolloutService {

    private final AccessService access;
    private final EnvironmentRepository environments;
    private final FlowSettingRepository settings;
    private final ManagedServiceRepository services;
    private final FlowVersionRepository versions;
    private final SdkInstanceService instances;
    private final SdkInstanceRepository snapshots;

    public FlowRolloutResponse get(long flowId, long environmentId, Caller caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        if (!environments.existsById(environmentId)) {
            throw new ResourceNotFoundException("Environment");
        }
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        List<ServiceRolloutResponse> rollout = current.stream()
                .flatMap(setting -> services.findByVersion(setting.getFlowVersionId()).stream()
                        .map(service -> summarize(current, setting, service)))
                .toList();
        log.debug("Found {} services of flow {} in environment {}", rollout.size(), flowId, environmentId);
        return new FlowRolloutResponse(rollout);
    }

    private ServiceRolloutResponse summarize(List<FlowSetting> current, FlowSetting setting, ManagedService service) {
        List<SdkInstance> affected =
                instances.findConnected(new ServiceEnvironment(service.getId(), setting.getEnvironmentId())).stream()
                        .filter(instance -> setting.equals(findSetting(current, instance)))
                        .toList();
        return new ServiceRolloutResponse(
                setting.getId(), service.getId(), service.getName(), affected.size(), countUpdated(setting, affected));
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

    private int countUpdated(FlowSetting setting, List<SdkInstance> affected) {
        KnownFlow expected = new KnownFlow(
                setting.getFlowId(),
                versions.findRandomId(setting.getFlowVersionId()),
                setting.getEnforcementMode(),
                setting.isEnabled());
        Set<String> snapshotIds = affected.stream()
                .map(SdkInstance::snapshotId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, List<KnownFlow>> known = snapshots.findSnapshots(snapshotIds);
        return (int) affected.stream()
                .filter(instance -> instance.snapshotId() != null)
                .filter(instance ->
                        known.getOrDefault(instance.snapshotId(), List.of()).contains(expected))
                .count();
    }
}
