package io.github.prottayray.guardian.server.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.prottayray.guardian.server.mapper.FlowFileMapper;
import io.github.prottayray.guardian.server.model.FlowFile;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.support.Wording;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// The SDK checks flow files that somebody wrote by hand, and has to give the same answers for the same file.
class FlowCheckExamplesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<String, Long> SERVICES = Map.of("booking", 1L, "payment", 2L);
    private static final ServiceAvailability ALL_ACTIVE =
            new ServiceAvailability(Set.of(1L, 2L), Set.of(1L, 2L), Set.of(1L, 2L));

    static Stream<JsonNode> examples() {
        return JSON.readTree(FlowCheckExamplesTest.class.getResourceAsStream("/flow-check-examples.json"))
                .path("examples")
                .valueStream();
    }

    @ParameterizedTest
    @MethodSource("examples")
    void whenFlowIsChecked_thenItsProblemsAreTheOnesOfTheExample(JsonNode example) {
        FlowFile file = JSON.treeToValue(example.path("flow"), FlowFile.class);
        FlowGraph graph = FlowFileMapper.toGraph(file, SERVICES, FlowGraph.empty());

        ValidationReport report = Wording.check(FlowValidator.validate(graph, ALL_ACTIVE));

        assertProblems(report.errors(), example, "errors");
        if (example.has("warnings")) {
            assertProblems(report.warnings(), example, "warnings");
        }
    }

    private static void assertProblems(List<ValidationIssue> found, JsonNode example, String kind) {
        assertThat(found)
                .as(example.path("case").asString() + ": " + found)
                .extracting(issue -> issue.code().name(), ValidationIssue::stageKey)
                .containsExactlyInAnyOrder(example.path(kind)
                        .valueStream()
                        .map(FlowCheckExamplesTest::toTuple)
                        .toArray(Tuple[]::new));
    }

    private static Tuple toTuple(JsonNode error) {
        UUID stageKey = error.path("stageKey").isNull()
                ? null
                : FlowFileMapper.toKey(error.path("stageKey").asString());
        return tuple(error.path("code").asString(), stageKey);
    }
}
