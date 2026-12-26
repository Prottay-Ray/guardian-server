package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.InstanceReports;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Finds the settings that should block requests of a service, although the service only monitors their flows. It asks
 * PostgreSQL once and Redis twice, however many settings there are. Call it outside of a transaction, so that a slow
 * Redis keeps no database connection.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MonitoredSettingService {

    private final InstanceReportService reports;
    private final AffectedInstanceService affectedInstances;

    // Needs all settings of the flows, because an instance uses the one of its own audience.
    public Set<Long> find(long serviceId, Collection<FlowSetting> settings) {
        List<FlowSetting> enforced = settings.stream()
                .filter(setting -> setting.isEnabled() && setting.getEnforcementMode() == EnforcementMode.ENFORCE)
                .toList();
        if (enforced.isEmpty()) {
            return Set.of();
        }
        Set<ServiceEnvironment> places = enforced.stream()
                .map(setting -> new ServiceEnvironment(serviceId, setting.getEnvironmentId()))
                .collect(Collectors.toSet());
        Set<Long> monitored = reports.find(places, List.of())
                .map(known -> select(enforced, settings, findMonitoring(known)))
                .orElse(Set.of());
        log.debug("Service {} only monitors {} of {} settings", serviceId, monitored.size(), enforced.size());
        return monitored;
    }

    private Set<Long> select(
            List<FlowSetting> enforced,
            Collection<FlowSetting> settings,
            Map<FlowEnvironment, List<SdkInstance>> monitoring) {
        Map<FlowEnvironment, List<FlowSetting>> current =
                settings.stream().collect(Collectors.groupingBy(MonitoredSettingService::placeOf));
        return enforced.stream()
                .filter(setting -> {
                    FlowEnvironment place = placeOf(setting);
                    List<SdkInstance> instances = monitoring.getOrDefault(place, List.of());
                    return !affectedInstances
                            .select(instances, current.get(place), setting)
                            .isEmpty();
                })
                .map(FlowSetting::getId)
                .collect(Collectors.toSet());
    }

    // The instances that only monitor a flow. They say so for each of its versions that they have.
    private Map<FlowEnvironment, List<SdkInstance>> findMonitoring(InstanceReports known) {
        Map<UUID, Long> flowIds = affectedInstances.findMonitoredFlowIds(known.states().values().stream()
                .flatMap(states -> states.values().stream())
                .toList());
        Map<FlowEnvironment, List<SdkInstance>> monitoring = new HashMap<>();
        known.connected()
                .forEach((place, instances) ->
                        instances.forEach(instance -> known.statesOf(place, List.of(instance)).stream()
                                .flatMap(state -> state.monitoredVersionIds().stream())
                                .map(flowIds::get)
                                .filter(Objects::nonNull)
                                .distinct()
                                .map(flowId -> new FlowEnvironment(flowId, place.environmentId()))
                                .forEach(flow -> monitoring
                                        .computeIfAbsent(flow, key -> new ArrayList<>())
                                        .add(instance))));
        return monitoring;
    }

    private static FlowEnvironment placeOf(FlowSetting setting) {
        return new FlowEnvironment(setting.getFlowId(), setting.getEnvironmentId());
    }
}
