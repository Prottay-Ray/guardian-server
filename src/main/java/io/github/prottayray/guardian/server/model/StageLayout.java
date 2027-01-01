package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Lookup;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/*
 * Gives stages a place on the canvas of the console, from top to bottom along the connectors. Those that the previous
 * version had stay where they were, and new ones come below all of them.
 */
public final class StageLayout {

    private static final double COLUMN_WIDTH = 296;
    private static final double ROW_HEIGHT = 180;

    private StageLayout() {}

    public static FlowGraph arrange(FlowGraph graph, FlowGraph previous) {
        Map<UUID, StageNode> known =
                previous.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
        double top = known.values().stream()
                .mapToDouble(stage -> stage.positionY() + ROW_HEIGHT)
                .max()
                .orElse(0);
        Map<UUID, StageNode> placed = new HashMap<>();
        int number = 0;
        for (List<StageNode> row : newRows(graph, known)) {
            for (int column = 0; column < row.size(); column++) {
                double middle = (row.size() - 1) / 2.0;
                StageNode stage = row.get(column);
                placed.put(stage.stageKey(), stage.at((column - middle) * COLUMN_WIDTH, top + number * ROW_HEIGHT));
            }
            number++;
        }
        List<StageNode> stages = graph.stages().stream()
                .map(stage -> {
                    StageNode before = known.get(stage.stageKey());
                    return before == null
                            ? Lookup.require(placed, stage.stageKey())
                            : stage.at(before.positionX(), before.positionY());
                })
                .toList();
        return new FlowGraph(graph.contextPropagationEnabled(), graph.sharesRequests(), stages, graph.connectors());
    }

    private static List<List<StageNode>> newRows(FlowGraph graph, Map<UUID, StageNode> known) {
        Map<UUID, StageNode> stages =
                graph.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
        FlowTopology topology = new FlowTopology(graph);
        Map<UUID, Integer> depths = new HashMap<>();
        List<List<StageNode>> rows = new ArrayList<>();
        for (UUID key : StageSequence.of(graph)) {
            // Those that come later in the sequence lead back to this stage.
            int depth = topology.predecessorsOf(key).stream()
                    .filter(depths::containsKey)
                    .mapToInt(before -> Lookup.require(depths, before) + 1)
                    .max()
                    .orElse(0);
            depths.put(key, depth);
            while (rows.size() <= depth) {
                rows.add(new ArrayList<>());
            }
            if (!known.containsKey(key)) {
                rows.get(depth).add(Lookup.require(stages, key));
            }
        }
        return rows.stream().filter(row -> !row.isEmpty()).toList();
    }
}
