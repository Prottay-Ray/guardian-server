package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.mapper.FlowHealthMapper;
import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.InstanceReports;
import io.github.prottayray.guardian.server.model.RunningVersion;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.ServiceReport;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.responsedto.FlowHealthResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Says for many flows at once whether they work, with the same rules as the rollout of one flow. It waits for
 * PostgreSQL and Redis as often for a hundred flows as for one.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowHealthService {

    private final FlowSettingRepository settings;
    private final RunningVersionService runningVersions;
    private final AffectedInstanceService affectedInstances;
    private final InstanceReportService reports;

    // By the ID of the flow. Empty when Redis does not answer.
    public Optional<Map<Long, List<FlowHealthResponse>>> find(List<Long> flowIds) {
        Map<FlowEnvironment, List<FlowSetting>> byPlace =
                settings.findByFlowIdInOrderByEnvironmentIdAscIdAsc(flowIds).stream()
                        .collect(Collectors.groupingBy(
                                FlowHealthService::placeOf, LinkedHashMap::new, Collectors.toList()));
        Map<Long, RunningVersion> versions = runningVersions.find(
                enabled(byPlace).map(FlowSetting::getFlowVersionId).collect(Collectors.toSet()));
        // The flow is off there, or somebody deleted it a moment ago.
        byPlace.values()
                .removeIf(current -> enabled(current).findAny().isEmpty()
                        || enabled(current).anyMatch(setting -> !versions.containsKey(setting.getFlowVersionId())));
        log.debug("Checking {} flows in their environments", byPlace.size());
        return ask(byPlace, versions)
                .map(known -> byPlace.entrySet().stream()
                        .collect(Collectors.groupingBy(
                                entry -> entry.getKey().flowId(),
                                Collectors.mapping(
                                        entry -> summarize(entry.getKey(), entry.getValue(), versions, known),
                                        Collectors.toList()))));
    }

    private Optional<InstanceReports> ask(
            Map<FlowEnvironment, List<FlowSetting>> byPlace, Map<Long, RunningVersion> versions) {
        Set<ServiceEnvironment> services = enabled(byPlace)
                .flatMap(setting -> versions.get(setting.getFlowVersionId()).graph().serviceIds().stream()
                        .map(serviceId -> new ServiceEnvironment(serviceId, setting.getEnvironmentId())))
                .collect(Collectors.toSet());
        return reports.find(
                services,
                enabled(byPlace)
                        .flatMap(setting ->
                                versions.get(setting.getFlowVersionId()).stages(placeOf(setting)))
                        .collect(Collectors.toSet()));
    }

    private FlowHealthResponse summarize(
            FlowEnvironment place,
            List<FlowSetting> current,
            Map<Long, RunningVersion> versions,
            InstanceReports known) {
        List<ServiceReport> services = enabled(current)
                .flatMap(setting -> report(current, setting, versions.get(setting.getFlowVersionId()), known))
                .toList();
        Map<Long, RunningVersion> running = enabled(current)
                .collect(Collectors.toMap(
                        FlowSetting::getId,
                        setting -> versions.get(setting.getFlowVersionId()),
                        (first, second) -> first,
                        LinkedHashMap::new));
        return FlowHealthMapper.toResponse(place, services, running, known.lastRequests());
    }

    private Stream<ServiceReport> report(
            List<FlowSetting> current, FlowSetting setting, RunningVersion version, InstanceReports known) {
        return version.graph().serviceIds().stream().sorted().map(serviceId -> {
            ServiceEnvironment service = new ServiceEnvironment(serviceId, setting.getEnvironmentId());
            return version.report(
                    service,
                    setting.getEnforcementMode(),
                    !setting.isWaiting(),
                    affectedInstances.select(known.connected().getOrDefault(service, List.of()), current, setting),
                    known);
        });
    }

    private static Stream<FlowSetting> enabled(Map<FlowEnvironment, List<FlowSetting>> byPlace) {
        return byPlace.values().stream().flatMap(FlowHealthService::enabled);
    }

    private static Stream<FlowSetting> enabled(List<FlowSetting> current) {
        return current.stream().filter(FlowSetting::isEnabled);
    }

    private static FlowEnvironment placeOf(FlowSetting setting) {
        return new FlowEnvironment(setting.getFlowId(), setting.getEnvironmentId());
    }
}
