package io.github.prottayray.guardian.server.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StageLayoutTest {

    private static final FlowGraph EMPTY = FlowGraph.empty();

    @Test
    void whenFlowHasBranchesAndLoops_thenEveryStageIsBelowThoseThatLeadToIt() {
        // 0 leads to 1 and 2, which join in 3. 1 also leads to 2, 2 repeats, and 3 leads back to 1.
        FlowGraph graph = graph(4, "0-1", "0-2", "1-2", "1-3", "2-3", "2-2", "3-1");

        assertThat(rowsOf(StageLayout.arrange(graph, EMPTY))).containsExactly(0.0, 180.0, 360.0, 540.0);
    }

    @Test
    void whenStagesAreInTheSameRow_thenTheyAreNextToEachOther() {
        FlowGraph arranged = StageLayout.arrange(graph(4, "0-1", "0-2", "0-3"), EMPTY);

        assertThat(rowsOf(arranged)).containsExactly(0.0, 180.0, 180.0, 180.0);
        assertThat(arranged.stages()).extracting(StageNode::positionX).containsExactly(0.0, -296.0, 0.0, 296.0);
    }

    @Test
    void whenStageWasThereBefore_thenItStaysAndNewOnesComeBelow() {
        FlowGraph before = new FlowGraph(true, false, List.of(stage(0).at(70, 500)), List.of());
        FlowGraph arranged = StageLayout.arrange(graph(3, "1-0", "0-2"), before);

        assertThat(arranged.stages().get(0).positionX()).isEqualTo(70);
        assertThat(rowsOf(arranged)).containsExactly(500.0, 680.0, 860.0);
    }

    private static List<Double> rowsOf(FlowGraph graph) {
        return graph.stages().stream().map(StageNode::positionY).toList();
    }

    private static FlowGraph graph(int stages, String... connectors) {
        return new FlowGraph(
                true,
                false,
                IntStream.range(0, stages).mapToObj(StageLayoutTest::stage).toList(),
                Arrays.stream(connectors)
                        .map(connector -> connector.split("-"))
                        .map(ends -> new Connector(key(Integer.parseInt(ends[0])), key(Integer.parseInt(ends[1]))))
                        .toList());
    }

    private static StageNode stage(int number) {
        return new StageNode(key(number), null, null, null, null, null, null, null, null, null, null);
    }

    private static UUID key(int number) {
        return new UUID(0, number);
    }
}
