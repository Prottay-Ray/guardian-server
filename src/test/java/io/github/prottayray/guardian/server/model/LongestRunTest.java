package io.github.prottayray.guardian.server.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class LongestRunTest {

    private static final long LONGEST = 30L * 24 * 60 * 60 * 1000;
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);

    @ParameterizedTest
    @EnumSource(StoragePolicy.class)
    void whenStagesFollowEachOther_thenTheirTimesAddUp(StoragePolicy policy) {
        // A marker of a last stage, which counts exactly once, ends with the time of the stage before it.
        FlowGraph graph = graph(
                List.of(stage(A, policy, 1000L, 1), stage(B, policy, 200L, 1), stage(C, policy, null, 1)),
                new Connector(A, B),
                new Connector(B, C));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(1200);
    }

    @Test
    void whenFlowHasBranches_thenTheLongestWayCounts() {
        FlowGraph graph = graph(
                List.of(stage(A, 1000L, 1), stage(B, 200L, 1), stage(C, 3000L, 1), stage(D, null, 1)),
                new Connector(A, B),
                new Connector(A, C),
                new Connector(B, D),
                new Connector(C, D));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(4000);
    }

    @Test
    void whenFlowHasSeveralBeginnings_thenTheLongestWayFromAnyCounts() {
        FlowGraph graph = graph(
                List.of(stage(A, 10L, 1), stage(B, 9000L, 1), stage(C, null, 1)),
                new Connector(A, C),
                new Connector(B, C));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(9000);
    }

    @Test
    void whenStageRepeats_thenItsTimeCountsForEachRepetition() {
        FlowGraph graph =
                graph(List.of(stage(A, 1000L, 3), stage(B, null, 1)), new Connector(A, A), new Connector(A, B));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(3000);
    }

    @Test
    void whenStageRepeatsWithoutLimit_thenThereIsNoEnd() {
        FlowGraph graph =
                graph(List.of(stage(A, 1000L, null), stage(B, null, 1)), new Connector(A, A), new Connector(A, B));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(LONGEST);
    }

    @Test
    void whenFlowHasLoop_thenThereIsNoEnd() {
        FlowGraph graph = graph(
                List.of(stage(A, 10L, 1), stage(B, 10L, 1), stage(C, 10L, 1), stage(D, null, 1)),
                new Connector(A, B),
                new Connector(B, C),
                new Connector(C, B),
                new Connector(C, D));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(LONGEST);
    }

    @Test
    void whenStageBeforeTheLastHasNoTime_thenThereIsNoEnd() {
        FlowGraph graph = graph(List.of(stage(A, null, 1), stage(B, null, 1)), new Connector(A, B));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(LONGEST);
    }

    @Test
    void whenTimesAreHuge_thenTheyEndAtTheLongestTime() {
        FlowGraph graph = graph(
                List.of(stage(A, Long.MAX_VALUE, 1), stage(B, LONGEST, Integer.MAX_VALUE), stage(C, null, 1)),
                new Connector(A, B),
                new Connector(B, B),
                new Connector(B, C));

        assertThat(LongestRun.millisOf(graph)).isEqualTo(LONGEST);
    }

    @Test
    void whenThereIsOnlyOneStage_thenNothingFollows() {
        assertThat(LongestRun.millisOf(graph(List.of(stage(A, null, 1))))).isZero();
    }

    private static FlowGraph graph(List<StageNode> stages, Connector... connectors) {
        return new FlowGraph(true, false, stages, Stream.of(connectors).toList());
    }

    private static StageNode stage(UUID key, Long ttlMs, Integer repeatMax) {
        return stage(key, StoragePolicy.CLIENT, ttlMs, repeatMax);
    }

    private static StageNode stage(UUID key, StoragePolicy policy, Long ttlMs, Integer repeatMax) {
        return new StageNode(
                key,
                1L,
                "Stage",
                policy,
                ttlMs,
                null,
                0.0,
                0.0,
                null,
                new ValidatorSpec(null, null, null, repeatMax, null, null));
    }
}
