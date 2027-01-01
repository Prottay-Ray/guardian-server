package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.mapper.StageMapper;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.repository.StageConnectorRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class FlowGraphReader {

    private final StageRepository stages;
    private final StageConnectorRepository connectors;

    public FlowGraph read(FlowVersion version) {
        return Lookup.require(readAll(List.of(version)), version.getId());
    }

    public Map<Long, FlowGraph> readAll(Collection<FlowVersion> versions) {
        List<Long> versionIds = versions.stream().map(FlowVersion::getId).toList();
        Map<Long, List<Stage>> stageRows =
                stages.findByVersions(versionIds).stream().collect(Collectors.groupingBy(Stage::getFlowVersionId));
        Map<Long, List<StageConnector>> connectorRows = connectors.findByVersions(versionIds).stream()
                .collect(Collectors.groupingBy(StageConnector::getFlowVersionId));
        log.debug("Read the graphs of flow versions {}", versionIds);
        return versions.stream()
                .collect(Collectors.toMap(
                        FlowVersion::getId,
                        version -> toGraph(
                                version,
                                stageRows.getOrDefault(version.getId(), List.of()),
                                connectorRows.getOrDefault(version.getId(), List.of()))));
    }

    private static FlowGraph toGraph(FlowVersion version, List<Stage> stages, List<StageConnector> connectors) {
        return new FlowGraph(
                version.isContextPropagationEnabled(),
                version.isSharesRequests(),
                stages.stream().map(StageMapper::toNode).toList(),
                toConnectors(connectors, stages));
    }

    private static List<Connector> toConnectors(List<StageConnector> connectors, List<Stage> stages) {
        Map<Long, UUID> keys = stages.stream().collect(Collectors.toMap(Stage::getId, Stage::getStageKey));
        return connectors.stream()
                .map(row -> new Connector(
                        Lookup.require(keys, row.getFromStageId()), Lookup.require(keys, row.getToStageId())))
                .toList();
    }
}
