package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.StageSequence;
import io.github.prottayray.guardian.server.model.WatchedStage;
import io.github.prottayray.guardian.server.responsedto.StageActivityResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class StageActivityMapper {

    private StageActivityMapper() {}

    public static List<StageActivityResponse> toResponses(
            long settingId, FlowEnvironment place, FlowGraph graph, Map<WatchedStage, Instant> lastRequests) {
        Map<UUID, StageNode> stages =
                graph.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
        return StageSequence.of(graph).stream()
                .map(stages::get)
                .map(stage -> new StageActivityResponse(
                        settingId,
                        stage.stageKey(),
                        stage.name(),
                        stage.requiredServiceId(),
                        lastRequests.get(WatchedStage.of(place, stage))))
                .toList();
    }
}
