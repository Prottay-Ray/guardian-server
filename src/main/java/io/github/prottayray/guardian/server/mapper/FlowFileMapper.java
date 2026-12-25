package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowFile;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.StageSequence;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class FlowFileMapper {

    private FlowFileMapper() {}

    // The rows of a version have no order, so everything is sorted.
    public static FlowFile toFile(Flow flow, FlowVersion version, FlowGraph graph, Map<Long, String> serviceNames) {
        List<UUID> order = StageSequence.of(graph);
        return new FlowFile(
                FlowFile.FORMAT_VERSION,
                flow.getName(),
                version.getVersion(),
                version.isContextPropagationEnabled(),
                graph.stages().stream()
                        .sorted(Comparator.comparing(stage -> order.indexOf(stage.stageKey())))
                        .map(stage -> toStage(stage, serviceNames.get(stage.serviceId())))
                        .toList(),
                graph.connectors().stream()
                        .sorted(Comparator.<Connector, Integer>comparing(
                                        connector -> order.indexOf(connector.fromStageKey()))
                                .thenComparing(connector -> order.indexOf(connector.toStageKey())))
                        .toList());
    }

    private static FlowFile.FileStage toStage(StageNode stage, String serviceName) {
        return new FlowFile.FileStage(
                stage.stageKey(),
                stage.name(),
                serviceName,
                stage.type(),
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.identifier(),
                // Means the same as none, whichever of them somebody saved.
                ValidatorSpec.DEFAULT.equals(stage.validator()) ? null : stage.validator());
    }
}
