package io.github.prottayray.guardian.server.model;

import static io.github.prottayray.guardian.server.support.BookingFlow.INITIATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.withConnector;
import static io.github.prottayray.guardian.server.support.BookingFlow.withStage;
import static io.github.prottayray.guardian.server.support.BookingFlow.withValidator;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.BookingFlow;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class FlowGraphTest {

    private static final ValidatorSpec WITHOUT_MAXIMUM = new ValidatorSpec(5L, 9L, null, null, "a", "b");

    @Test
    void whenStageHasNoConnectorToItself_thenMissingMaximumMeansOnce() {
        FlowGraph graph = withStage(BookingFlow.graph(1), INITIATE, stage -> withValidator(stage, WITHOUT_MAXIMUM));

        assertThat(validatorOf(graph)).isEqualTo(new ValidatorSpec(5L, 9L, 1, 1, "a", "b"));
    }

    @Test
    void whenStageHasConnectorToItself_thenMissingMaximumMeansAnyNumberOfTimes() {
        FlowGraph graph = withStage(
                withConnector(BookingFlow.graph(1), INITIATE, INITIATE),
                INITIATE,
                stage -> withValidator(stage, WITHOUT_MAXIMUM));

        assertThat(validatorOf(graph).repeatMax()).isNull();
        FlowGraph withoutConnector =
                new FlowGraph(true, false, graph.stages(), BookingFlow.graph(1).connectors());
        assertThat(validatorOf(withoutConnector).repeatMax()).isEqualTo(1);
    }

    // A request is checked after it was read, so that the answer can say which entry is wrong.
    @Test
    void whenEntriesAreNull_thenGraphCanBeRead() {
        List<StageNode> stages = Collections.singletonList(null);
        List<Connector> connectors = Collections.singletonList(null);

        assertThat(new FlowGraph(true, false, stages, connectors).stages()).isEqualTo(stages);
    }

    private static ValidatorSpec validatorOf(FlowGraph graph) {
        return graph.stages().stream()
                .filter(stage -> stage.stageKey().equals(INITIATE))
                .findFirst()
                .orElseThrow()
                .validator();
    }
}
