package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.model.InstanceReports;
import io.github.prottayray.guardian.server.model.KnownFlow;
import io.github.prottayray.guardian.server.model.RunningVersion;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.ServiceReadiness;
import io.github.prottayray.guardian.server.model.SettingReadiness;
import io.github.prottayray.guardian.server.model.VersionCheck;
import io.github.prottayray.guardian.server.repository.InstanceReportRepository;
import io.github.prottayray.guardian.server.repository.ListeningRepository;
import io.github.prottayray.guardian.server.repository.SdkInstanceRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Says which connected instances have the version of a setting and can use it. For many settings, it waits for
 * PostgreSQL and Redis as often as for one.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VersionReadinessService {

    private final RunningVersionService runningVersions;
    private final AffectedInstanceService affectedInstances;
    private final InstanceReportRepository reports;
    private final SdkInstanceRepository instances;
    private final ListeningRepository listening;
    private final RedisOutageService redis;
    private final Clock clock;

    // Call it every few seconds. Otherwise the server no longer knows whether it heard from every instance.
    public void keepListening() {
        boolean kept = redis.ask(() -> listening.renew(clock.instant())).isPresent();
        log.trace("Listening to instances: {}", kept);
    }

    // By the ID of the setting. Needs all settings of the same flows. Empty while Redis does not work.
    public Optional<Map<Long, SettingReadiness>> find(Collection<FlowSetting> asked, List<FlowSetting> all) {
        Map<Long, RunningVersion> versions = runningVersions.find(
                asked.stream().map(FlowSetting::getFlowVersionId).collect(Collectors.toSet()));
        // The flow of the others was deleted a moment ago.
        List<FlowSetting> found = asked.stream()
                .filter(setting -> versions.containsKey(setting.getFlowVersionId()))
                .toList();
        Set<ServiceEnvironment> services = found.stream()
                .flatMap(setting -> services(setting, versions.get(setting.getFlowVersionId())))
                .collect(Collectors.toSet());
        Instant now = clock.instant();
        log.debug("Checking who has the versions of {} settings", found.size());
        return redis.ask(() -> {
            InstanceReports told = reports.find(services, List.of(), now);
            // After the instances. Otherwise nobody notices when Redis loses them in between.
            boolean known = SdkInstance.areAllKnown(listening.renew(now), now);
            Map<String, List<KnownFlow>> snapshots = findSnapshots(told);
            return found.stream().collect(Collectors.toMap(FlowSetting::getId, setting -> {
                VersionCheck check = new VersionCheck(
                        setting.getFlowId(),
                        versions.get(setting.getFlowVersionId()),
                        told,
                        snapshots,
                        setting.getStart().waitingSince(),
                        Objects.requireNonNullElse(setting.getStart().startedAt(), now));
                return new SettingReadiness(known, check(setting, all, check));
            }));
        });
    }

    private Map<String, List<KnownFlow>> findSnapshots(InstanceReports told) {
        return instances.findSnapshots(told.connected().values().stream()
                .flatMap(List::stream)
                .map(SdkInstance::snapshotId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
    }

    private static Stream<ServiceEnvironment> services(FlowSetting setting, RunningVersion version) {
        return version.graph().serviceIds().stream()
                .sorted()
                .map(serviceId -> new ServiceEnvironment(serviceId, setting.getEnvironmentId()));
    }

    private List<ServiceReadiness> check(FlowSetting setting, List<FlowSetting> all, VersionCheck check) {
        List<FlowSetting> current = all.stream()
                .filter(other -> other.getFlowId().equals(setting.getFlowId())
                        && other.getEnvironmentId().equals(setting.getEnvironmentId()))
                .toList();
        InstanceReports told = check.told();
        return services(setting, check.version())
                .map(place -> check.ofService(
                        place,
                        affectedInstances.select(told.connected().getOrDefault(place, List.of()), current, setting),
                        affectedInstances.select(told.gone().getOrDefault(place, List.of()), current, setting)))
                .toList();
    }
}
