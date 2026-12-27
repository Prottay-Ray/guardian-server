package io.github.prottayray.guardian.server.model;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// A version of a flow that somebody wants to publish, and to whom.
public record PlannedPublication(
        long flowId, long projectId, FlowGraph graph, long environmentId, AudienceScope audiences) {

    // In the order of the flow. A draft can have stages without a service or a matcher.
    public List<StageNode> stagesWithRequest() {
        Map<?, StageNode> byKey =
                graph.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
        return StageSequence.of(graph).stream()
                .map(byKey::get)
                .filter(stage -> stage.serviceId() != null
                        && stage.identifier() != null
                        && stage.identifier().requestMatcher() != null)
                .toList();
    }
}
