package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.DeliveredStage;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.InstanceState.VersionState;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.WatchedStage;
import io.github.prottayray.guardian.server.repository.InstanceStateRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import io.github.prottayray.guardian.server.requestdto.InstanceStateRequest;
import io.github.prottayray.guardian.server.requestdto.VersionStateRequest;
import io.github.prottayray.guardian.server.util.Lookup;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Keeps what an instance reports. It can only say something about its own stages in versions that it receives, so a
 * service cannot make another flow look healthy or broken.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InstanceStateService {

    private final VersionDeliveryRepository deliveries;
    private final StageRepository stages;
    private final InstanceStateRepository states;
    private final SdkInstanceService instances;
    private final Clock clock;

    public void record(SdkIdentity caller, InstanceStateRequest report) {
        ServiceEnvironment service = new ServiceEnvironment(caller.serviceId(), caller.environmentId());
        // Otherwise a service could fill Redis with instances that do not exist.
        if (!instances.isKnown(service, caller.instanceId())) {
            log.debug("Ignored the report of {}, which has not asked for the settings", caller);
            return;
        }
        List<DeliveredStage> own = findOwnStages(caller, report);
        Map<UUID, Set<UUID>> keysByVersion = own.stream()
                .collect(Collectors.groupingBy(
                        DeliveredStage::versionId, Collectors.mapping(DeliveredStage::stageKey, Collectors.toSet())));
        List<VersionState> known = report.versions().stream()
                .filter(version -> keysByVersion.containsKey(version.flowVersionId()))
                .map(version -> toState(version, Lookup.require(keysByVersion, version.flowVersionId())))
                .toList();
        states.record(service, caller.instanceId(), new InstanceState(report.serverSideStorage(), known));
        recordRequests(caller, report, own);
    }

    private List<DeliveredStage> findOwnStages(SdkIdentity caller, InstanceStateRequest report) {
        Set<UUID> requested = report.versions().stream()
                .map(VersionStateRequest::flowVersionId)
                .collect(Collectors.toSet());
        if (requested.isEmpty()) {
            return List.of();
        }
        return stages.findOfService(deliveries.findVersionIds(caller, requested), caller.serviceId());
    }

    private void recordRequests(SdkIdentity caller, InstanceStateRequest report, List<DeliveredStage> own) {
        Map<UUID, Set<UUID>> matched = report.versions().stream()
                .collect(Collectors.toMap(
                        VersionStateRequest::flowVersionId,
                        version -> Set.copyOf(version.matchedStageKeys()),
                        (first, second) -> second));
        Set<WatchedStage> requested = own.stream()
                .filter(stage -> Lookup.require(matched, stage.versionId()).contains(stage.stageKey()))
                .map(stage -> WatchedStage.of(caller.environmentId(), stage))
                .collect(Collectors.toSet());
        states.recordRequests(requested, clock.instant());
    }

    private static VersionState toState(VersionStateRequest version, Set<UUID> ownStages) {
        return new VersionState(
                version.flowVersionId(),
                version.problem(),
                version.problem() == null ? null : version.usesOlderVersion(),
                Boolean.TRUE.equals(version.monitoredByService()),
                version.unhandledStageKeys().stream()
                        .filter(ownStages::contains)
                        .distinct()
                        .toList());
    }
}
