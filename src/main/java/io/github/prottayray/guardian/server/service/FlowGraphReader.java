package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.mapper.StageMapper;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.repository.StageConnectorRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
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
        List<Long> versionIds = List.of(version.getId());
        List<Stage> stageRows = stages.findByVersions(versionIds);
        List<StageConnector> connectorRows = connectors.findByVersions(versionIds);
        log.debug("Read flow version {} with {} stages", version.getId(), stageRows.size());
        return new FlowGraph(
                version.isContextPropagationEnabled(),
                version.getEnforcementMode(),
                stageRows.stream().map(StageMapper::toNode).toList(),
                toConnectors(connectorRows, stageRows));
    }

    private static List<Connector> toConnectors(List<StageConnector> connectors, List<Stage> stages) {
        Map<Long, UUID> keys = stages.stream().collect(Collectors.toMap(Stage::getId, Stage::getStageKey));
        return connectors.stream()
                .map(row -> new Connector(keys.get(row.getFromStageId()), keys.get(row.getToStageId())))
                .toList();
    }
}
