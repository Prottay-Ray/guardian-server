package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.mapper.ConfigurationMapper;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.StageConnectorRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
import io.github.prottayray.guardian.server.responsedto.FlowVersionConfigurationResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigurationAssembler {

    private final FlowVersionRepository versions;
    private final StageRepository stages;
    private final StageConnectorRepository connectors;
    private final ManagedServiceRepository services;

    public List<FlowVersionConfigurationResponse> assemble(List<Long> versionIds, long callingServiceId) {
        List<Stage> stageRows = stages.findByVersions(versionIds);
        Map<Long, List<Stage>> stagesByVersion =
                stageRows.stream().collect(Collectors.groupingBy(Stage::getFlowVersionId));
        Map<Long, List<StageConnector>> connectorsByVersion = connectors.findByVersions(versionIds).stream()
                .collect(Collectors.groupingBy(StageConnector::getFlowVersionId));
        Map<Long, String> serviceNames = serviceNames(stageRows);
        log.debug("Loaded {} stages of {} flow versions", stageRows.size(), versionIds.size());
        return versions.findAllById(versionIds).stream()
                .sorted(Comparator.comparing(FlowVersion::getId))
                .map(version -> ConfigurationMapper.toResponse(
                        version,
                        Lookup.require(stagesByVersion, version.getId()),
                        connectorsByVersion.getOrDefault(version.getId(), List.of()),
                        serviceNames,
                        callingServiceId))
                .toList();
    }

    private Map<Long, String> serviceNames(List<Stage> stageRows) {
        Set<Long> serviceIds = stageRows.stream().map(Stage::getServiceId).collect(Collectors.toSet());
        return services.findAllById(serviceIds).stream()
                .collect(Collectors.toMap(ManagedService::getId, ManagedService::getName));
    }
}
