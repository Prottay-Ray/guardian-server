package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/*
 * Which stages need the server-side storage of their services: those whose run can be there before or after them, and
 * those with a lookup.
 */
public final class ServerStorageUse {

    private ServerStorageUse() {}

    public static Set<Long> servicesThatNeedIt(FlowGraph graph) {
        Set<UUID> stageKeys = stagesThatNeedIt(graph);
        return graph.stages().stream()
                .filter(stage -> stage.serviceId() != null && stageKeys.contains(stage.stageKey()))
                .map(StageNode::serviceId)
                .collect(Collectors.toSet());
    }

    public static Set<UUID> stagesThatNeedIt(FlowGraph graph) {
        FlowTopology topology = new FlowTopology(graph);
        Map<UUID, StageNode> stages =
                graph.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
        return graph.stages().stream()
                .filter(stage -> stage.keepsRunOnServer()
                        || usesLookup(stage)
                        || topology.predecessorsOf(stage.stageKey()).stream()
                                .map(stages::get)
                                .filter(Objects::nonNull)
                                .anyMatch(StageNode::keepsRunOnServer))
                .map(StageNode::stageKey)
                .collect(Collectors.toSet());
    }

    private static boolean usesLookup(StageNode stage) {
        ResolutionPolicy policy =
                stage.identifier() == null ? null : stage.identifier().resolutionPolicy();
        return policy != null && policy.usesLookup();
    }
}
