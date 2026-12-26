package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import io.github.prottayray.guardian.server.responsedto.ServiceFlowSettingResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Finds where flows check requests of a service, and whether the service lets them block.
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceFlowSettingService {

    private final FlowSettingRepository settings;
    private final VersionDeliveryRepository deliveries;
    private final MonitoredSettingService monitoredSettings;

    // By the ID of their flow.
    public Map<Long, List<ServiceFlowSettingResponse>> find(long serviceId) {
        Set<Long> withService = Set.copyOf(deliveries.findSettingIdsWithService(serviceId));
        List<FlowSetting> ofSameFlows = settings.findOfSameFlows(withService);
        Set<Long> monitored = monitoredSettings.find(serviceId, ofSameFlows);
        log.debug("Service {} is part of {} settings", serviceId, withService.size());
        return ofSameFlows.stream()
                .filter(setting -> withService.contains(setting.getId()))
                .collect(Collectors.groupingBy(
                        FlowSetting::getFlowId,
                        Collectors.mapping(
                                setting -> new ServiceFlowSettingResponse(
                                        setting.getEnvironmentId(),
                                        setting.getState().audienceIds(),
                                        setting.getEnforcementMode(),
                                        monitored.contains(setting.getId())),
                                Collectors.toList())));
    }
}
