package io.github.prottayray.guardian.server.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StageSequenceTest {

    @Test
    void whenFlowBranches_thenStageComesAfterAllThatLeadToIt() {
        // 5 leads to 4 and 3, both lead to 1, and 5 also leads there directly.
        assertThat(order("5-4 5-3 4-1 3-1 5-1")).containsExactly(5L, 3L, 4L, 1L);
    }

    @Test
    void whenStagesLeadBack_thenOrderBeginsWithTheFirstStage() {
        // 4 and 3 lead to each other, 3 also to itself.
        assertThat(order("9-4 4-3 3-4 3-3 3-1")).containsExactly(9L, 4L, 3L, 1L);
    }

    @Test
    void whenKeysHaveHighBits_thenTheyAreOrderedAsTheirText() {
        UUID high = UUID.fromString("f0000000-0000-4000-8000-000000000001");
        UUID low = UUID.fromString("10000000-0000-4000-8000-000000000001");

        assertThat(StageSequence.of(new FlowGraph(true, false, List.of(stage(high), stage(low)), List.of())))
                .containsExactly(low, high);
    }

    private static List<Long> order(String connectors) {
        List<Connector> parsed = Arrays.stream(connectors.split(" "))
                .map(text -> text.split("-"))
                .map(ends -> new Connector(key(ends[0]), key(ends[1])))
                .toList();
        List<StageNode> stages = Arrays.stream(connectors.split("[ -]"))
                .distinct()
                .map(number -> stage(key(number)))
                .toList();
        return StageSequence.of(new FlowGraph(true, false, stages, parsed)).stream()
                .map(UUID::getLeastSignificantBits)
                .toList();
    }

    private static UUID key(String number) {
        return new UUID(0, Long.parseLong(number));
    }

    private static StageNode stage(UUID key) {
        return new StageNode(key, null, null, null, null, null, null, null, null, null, null);
    }
}
