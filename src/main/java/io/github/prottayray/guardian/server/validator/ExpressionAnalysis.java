package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

// Compiles every expression of a graph once, so that several rules can use the results.
final class ExpressionAnalysis {

    private final Map<UUID, Map<ExpressionKind, ExpressionResult>> results;

    ExpressionAnalysis(FlowGraph graph) {
        results = graph.stages().stream()
                .collect(Collectors.toMap(StageNode::stageKey, ExpressionAnalysis::analyze, (first, second) -> first));
    }

    Map<ExpressionKind, ExpressionResult> resultsOf(StageNode stage) {
        return results.get(stage.stageKey());
    }

    Optional<ExpressionResult> resultOf(StageNode stage, ExpressionKind kind) {
        return Optional.ofNullable(resultsOf(stage).get(kind));
    }

    private static Map<ExpressionKind, ExpressionResult> analyze(StageNode stage) {
        Map<ExpressionKind, String> sources = new EnumMap<>(ExpressionKind.class);
        if (stage.identifier() != null) {
            sources.put(ExpressionKind.REQUEST_MATCHER, stage.identifier().requestMatcher());
            sources.put(ExpressionKind.LOOKUP_PARAMS, stage.identifier().lookupParams());
            sources.put(ExpressionKind.INDEX_PARAMS, stage.identifier().indexParams());
        }
        ValidatorSpec validator = stage.validatorOrDefault();
        sources.put(ExpressionKind.REQUEST_VALIDATOR, validator.requestValidator());
        sources.put(ExpressionKind.RESPONSE_VALIDATOR, validator.responseValidator());

        Map<ExpressionKind, ExpressionResult> results = new EnumMap<>(ExpressionKind.class);
        sources.forEach((kind, source) -> {
            if (source != null) {
                results.put(kind, ExpressionChecker.check(kind, source));
            }
        });
        return results;
    }
}
