package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowFile;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.StageLayout;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.StageSequence;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.util.Lookup;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class FlowFileMapper {

    // UUID.fromString also accepts shorter texts, such as 1-1-1-1-1.
    private static final Pattern UUID_TEXT =
            Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);

    private FlowFileMapper() {}

    // The rows of a version have no order, so everything is sorted.
    public static FlowFile toFile(Flow flow, FlowVersion version, FlowGraph graph, Map<Long, String> serviceNames) {
        List<UUID> order = StageSequence.of(graph);
        return new FlowFile(
                FlowFile.FORMAT_VERSION,
                flow.getName(),
                version.getVersion(),
                version.isContextPropagationEnabled(),
                version.isSharesRequests(),
                graph.stages().stream()
                        .sorted(Comparator.comparing(stage -> order.indexOf(stage.stageKey())))
                        .map(stage -> toStage(stage, Lookup.require(serviceNames, stage.requiredServiceId())))
                        .toList(),
                graph.connectors().stream()
                        .sorted(Comparator.<Connector, Integer>comparing(
                                        connector -> order.indexOf(connector.fromStageKey()))
                                .thenComparing(connector -> order.indexOf(connector.toStageKey())))
                        .map(connector -> new FlowFile.FileConnector(
                                connector.fromStageKey().toString(),
                                connector.toStageKey().toString()))
                        .toList());
    }

    private static FlowFile.FileStage toStage(StageNode stage, String serviceName) {
        return new FlowFile.FileStage(
                stage.stageKey().toString(),
                stage.requiredName(),
                serviceName,
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextKeys(),
                toIdentifier(stage.requiredIdentifier()),
                // Means the same as none, whichever of them somebody saved.
                ValidatorSpec.DEFAULT.equals(stage.validator()) ? null : stage.validator());
    }

    private static FlowFile.FileIdentifier toIdentifier(IdentifierSpec identifier) {
        return new FlowFile.FileIdentifier(
                identifier.requiredMatcher(),
                identifier.requiredResolution(),
                identifier.lookupParams(),
                identifier.indexParams());
    }

    // Stages that the previous graph has too keep their place.
    public static FlowGraph toGraph(FlowFile file, Map<String, Long> serviceIds, FlowGraph previous) {
        List<StageNode> stages = file.stages().stream()
                .map(stage -> toNode(stage, Lookup.require(serviceIds, stage.service())))
                .toList();
        List<Connector> connectors = file.connectors().stream()
                .map(connector -> new Connector(toKey(connector.fromStageKey()), toKey(connector.toStageKey())))
                .distinct()
                .toList();
        return StageLayout.arrange(
                FlowGraph.withDefaults(file.contextPropagationEnabled(), file.sharesRequests(), stages, connectors),
                previous);
    }

    /*
     * An exported file has the keys of the flow. Any other text always gives the same key, so that versions which were
     * imported one after another can be compared.
     */
    public static UUID toKey(String stageKey) {
        return UUID_TEXT.matcher(stageKey).matches()
                ? UUID.fromString(stageKey)
                : UUID.nameUUIDFromBytes(stageKey.getBytes(StandardCharsets.UTF_8));
    }

    private static StageNode toNode(FlowFile.FileStage stage, Long serviceId) {
        FlowFile.FileIdentifier identifier = stage.identifier();
        return new StageNode(
                toKey(stage.stageKey()),
                serviceId,
                stage.name(),
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextKeys(),
                0.0,
                0.0,
                new IdentifierSpec(
                        identifier.requestMatcher(),
                        identifier.resolutionPolicy(),
                        identifier.lookupParams(),
                        identifier.indexParams()),
                stage.validator());
    }
}
