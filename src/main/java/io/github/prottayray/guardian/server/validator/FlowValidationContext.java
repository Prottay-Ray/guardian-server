package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.FlowTopology;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.List;
import java.util.Set;
import java.util.UUID;

record FlowValidationContext(
        FlowGraph graph, FlowTopology topology, ServiceAvailability services, ExpressionAnalysis expressions) {

    FlowValidationContext(FlowGraph graph, ServiceAvailability services) {
        this(graph, new FlowTopology(graph), services, new ExpressionAnalysis(graph));
    }

    List<StageNode> stages() {
        return graph.stages();
    }

    List<StageNode> predecessorsOf(StageNode stage) {
        Set<UUID> keys = topology.predecessorsOf(stage.stageKey());
        return stages().stream()
                .filter(candidate -> keys.contains(candidate.stageKey()))
                .toList();
    }
}
