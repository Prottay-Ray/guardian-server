package io.github.prottayray.guardian.server.trial;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.SeenRequest;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.TrialRequest;
import io.github.prottayray.guardian.server.model.TrialStart;
import io.github.prottayray.guardian.server.model.TrialStep;
import io.github.prottayray.guardian.server.model.TriedRun;
import io.github.prottayray.guardian.server.model.TriedStep;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

// The SDK sends the same requests to a real server, so a flow that is tried here behaves as in an application.
class FlowExamplesTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_LONG_FOR_INTS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final JsonNode FILE = readFile();
    private static final long SERVICE = 1;
    private static final long TOLERANCE_MS = 999;

    private static JsonNode readFile() {
        InputStream file = FlowExamplesTest.class.getResourceAsStream("/flow-examples.json");
        return JSON.readTree(file);
    }

    @TestFactory
    Stream<DynamicTest> whenRequestIsRead_thenExpressionsSeeWhatTheFileSays() {
        return elementsOf(FILE.get("requests"))
                .map(example -> DynamicTest.dynamicTest(
                        example.get("name").stringValue(),
                        () -> assertSeen(
                                RequestReader.read(JSON.treeToValue(
                                        withDefaults("request", example.get("request")), TrialRequest.class)),
                                example.get("sees"))));
    }

    private static void assertSeen(SeenRequest seen, JsonNode expected) {
        Map<String, Object> values = new HashMap<>();
        values.put("method", seen.method());
        values.put("path", seen.path());
        values.put("query", seen.query());
        values.put("body", seen.bodyProblem() == null ? seen.body() : "UNREADABLE");
        toMap(expected).forEach((name, value) -> {
            if ("headers".equals(name)) {
                toMap(expected.get(name))
                        .forEach((header, text) -> assertThat(seen.headers()).containsEntry(header, (String) text));
            } else {
                assertThat(values.get(name)).as(name).isEqualTo(value);
            }
        });
    }

    @TestFactory
    Stream<DynamicTest> whenStepsFollowEachOther_thenOutcomesAreThoseOfTheFile() {
        return elementsOf(FILE.get("cases"))
                .map(example -> DynamicTest.dynamicTest(example.get("name").stringValue(), () -> play(example)));
    }

    private static void play(JsonNode example) {
        List<JsonNode> steps = elementsOf(example.get("steps")).toList();
        List<TriedStep> results = FlowTrial.play(
                toGraph(example.get("flow")),
                toStart(example.get("startAfter")),
                steps.stream().map(FlowExamplesTest::toStep).toList());
        for (int index = 0; index < steps.size(); index++) {
            assertOutcome(
                    index + 1,
                    results.get(index),
                    withDefaults("expected", steps.get(index).get("expected")));
        }
    }

    private static void assertOutcome(int number, TriedStep result, JsonNode expected) {
        assertThat(List.of(
                        String.valueOf(result.outcome()),
                        String.valueOf(result.stageKey()),
                        String.valueOf(result.blockedReason()),
                        String.valueOf(result.rule())))
                .as("step " + number)
                .containsExactly(
                        expected.get("outcome").asString(),
                        String.valueOf(keyOf(expected.get("stageKey"))),
                        textOf(expected.get("blockedReason")),
                        textOf(expected.get("rule")));
        if (expected.has("runAfter")) {
            assertRun(number, result.runAfter(), expected.get("runAfter"));
        }
    }

    private static void assertRun(int number, TriedRun run, JsonNode expected) {
        if (expected.isNull()) {
            assertThat(run).as("run after step " + number).isNull();
            return;
        }
        assertThat(run.stageKey()).isEqualTo(keyOf(expected.get("stageKey")));
        assertThat(run.stageCount()).isEqualTo(expected.get("stageCount").asLong());
        assertThat(run.storagePolicy())
                .hasToString(expected.get("storagePolicy").asString());
        // The SDK rounds, because its Redis has a clock that goes on.
        assertThat(run.expiresAfterMs())
                .isBetween(
                        expected.get("expiresAfterMs").asLong() - TOLERANCE_MS,
                        expected.get("expiresAfterMs").asLong() + TOLERANCE_MS);
        assertThat(run.context()).isEqualTo(toMap(expected.get("context")));
    }

    private static FlowGraph toGraph(JsonNode flow) {
        JsonNode all = withDefaults("flow", flow);
        return new FlowGraph(
                all.get("contextPropagationEnabled").booleanValue(),
                false,
                elementsOf(all.get("stages"))
                        .map(stage -> toStage(withDefaults("stage", stage)))
                        .toList(),
                elementsOf(all.get("connectors"))
                        .map(connector -> new Connector(keyOf(connector.get("from")), keyOf(connector.get("to"))))
                        .toList());
    }

    // The fields of identifier and validator are directly in the stage.
    private static StageNode toStage(ObjectNode stage) {
        UUID stageKey = keyOf(stage.get("stageKey"));
        boolean isOfThisService = "booking-service".equals(stage.get("service").stringValue());
        IdentifierSpec identifier = JSON.treeToValue(stage, IdentifierSpec.class);
        ValidatorSpec validator = JSON.treeToValue(stage, ValidatorSpec.class);
        stage.remove("stageKey");
        StageNode settings = JSON.treeToValue(stage, StageNode.class);
        return new StageNode(
                stageKey,
                isOfThisService ? SERVICE : SERVICE + 1,
                null,
                null,
                settings.storagePolicy(),
                settings.ttlMs(),
                settings.contextWhitelist(),
                null,
                null,
                identifier,
                validator);
    }

    private static TrialStart toStart(JsonNode start) {
        return start == null ? null : new TrialStart(keyOf(start.get("stageKey")), toMap(start.get("context")));
    }

    private static TrialStep toStep(JsonNode example) {
        ObjectNode step = withDefaults("step", example);
        step.put("serviceId", SERVICE);
        step.set("request", withDefaults("request", step.get("request")));
        return JSON.treeToValue(step, TrialStep.class);
    }

    private static ObjectNode withDefaults(String kind, JsonNode values) {
        ObjectNode merged = (ObjectNode) FILE.get("defaults").get(kind).deepCopy();
        merged.setAll((ObjectNode) values);
        return merged;
    }

    private static UUID keyOf(JsonNode name) {
        return name.isNull() ? null : UUID.nameUUIDFromBytes(name.stringValue().getBytes(StandardCharsets.UTF_8));
    }

    private static String textOf(JsonNode value) {
        return value.isNull() ? "null" : value.stringValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(JsonNode node) {
        return JSON.convertValue(node, Map.class);
    }

    private static Stream<JsonNode> elementsOf(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false);
    }
}
