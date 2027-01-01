package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.ExpressionPart;
import io.github.prottayray.guardian.server.model.ExpressionRead;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.LookupValues;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/*
 * Evaluates the expressions of stages, and says for each of their conditions how it went. The conditions are evaluated
 * one by one, which gives the same result as CEL: false when one is false, and otherwise an error when one fails.
 */
final class ExpressionEvaluator {

    private static final int MAX_READS = 20;

    // For one call, because the same matchers are needed in every step.
    private final Map<Key, List<Condition>> compiled = new HashMap<>();
    private final WorkBudget budget = new WorkBudget();

    static @Nullable String sourceOf(StageNode stage, ExpressionKind kind) {
        IdentifierSpec identifier = stage.identifier();
        return switch (kind) {
            case REQUEST_MATCHER -> identifier == null ? null : identifier.requestMatcher();
            case LOOKUP_PARAMS -> identifier == null ? null : identifier.lookupParams();
            case INDEX_PARAMS -> identifier == null ? null : identifier.indexParams();
            case REQUEST_VALIDATOR -> stage.validatorOrDefault().requestValidator();
            case RESPONSE_VALIDATOR -> stage.validatorOrDefault().responseValidator();
        };
    }

    // Empty when the expression is missing or has a mistake.
    Optional<Evaluation> evaluate(StageNode stage, ExpressionKind kind, Map<String, ?> variables) {
        List<Condition> conditions = conditionsOf(stage, kind);
        return conditions.isEmpty() ? Optional.empty() : Optional.of(evaluate(stage, conditions, variables));
    }

    // For lookup and index parameters, which return groups of values. Empty when the expression has a mistake.
    Optional<LookupValues> evaluateGroups(StageNode stage, ExpressionKind kind, Map<String, ?> variables) {
        List<Condition> conditions = conditionsOf(stage, kind);
        if (conditions.isEmpty()) {
            return Optional.empty();
        }
        // Nothing joins groups with &&, so there is only one.
        Condition expression = conditions.get(0);
        WorkCounter counter = new WorkCounter();
        Object result = expression.calculate(viewsOf(variables), counter).orElse(null);
        budget.spend(counter.totalWork(), stage.stageKey());
        return Optional.of(GroupReader.read(result, readsOf(expression, MAX_READS, variables)));
    }

    // Separate, because only a few of many evaluations are shown.
    Evaluation explain(StageNode stage, ExpressionKind kind, Map<String, ?> variables, Evaluation evaluation) {
        List<Condition> conditions = conditionsOf(stage, kind);
        List<ExpressionPart> parts = new ArrayList<>();
        int remaining = MAX_READS;
        for (int index = 0; index < conditions.size(); index++) {
            ExpressionPart part = evaluation.parts().get(index);
            Condition condition = conditions.get(index);
            boolean isUsed = part.result() != EvaluationResult.NOT_NEEDED;
            List<ExpressionRead> reads = isUsed ? readsOf(condition, remaining, variables) : List.of();
            remaining -= reads.size();
            parts.add(new ExpressionPart(
                    part.start(),
                    part.end(),
                    part.result(),
                    reads,
                    isUsed && condition.operands().mixTextAndNumber(variables)));
        }
        return new Evaluation(evaluation.result(), parts);
    }

    private Evaluation evaluate(StageNode stage, List<Condition> conditions, Map<String, ?> variables) {
        Map<String, Object> views = viewsOf(variables);
        List<ExpressionPart> parts = new ArrayList<>();
        EvaluationResult result = EvaluationResult.TRUE;
        WorkCounter counter = new WorkCounter();
        for (Condition condition : conditions) {
            EvaluationResult partial =
                    result == EvaluationResult.FALSE ? EvaluationResult.NOT_NEEDED : condition.evaluate(views, counter);
            parts.add(condition.partWith(partial));
            if (partial == EvaluationResult.FALSE || partial == EvaluationResult.ERROR) {
                result = partial;
            }
        }
        budget.spend(counter.totalWork(), stage.stageKey());
        return new Evaluation(result, parts);
    }

    private static List<ExpressionRead> readsOf(Condition condition, int limit, Map<String, ?> variables) {
        return condition.reads().stream()
                .limit(limit)
                .map(path -> ValueReader.read(path, variables))
                .toList();
    }

    private static Map<String, Object> viewsOf(Map<String, ?> variables) {
        Map<String, Object> views = new HashMap<>();
        variables.forEach((name, value) -> views.put(name, ValueView.of(value)));
        return views;
    }

    private List<Condition> conditionsOf(StageNode stage, ExpressionKind kind) {
        String source = sourceOf(stage, kind);
        if (source == null) {
            return List.of();
        }
        return compiled.computeIfAbsent(new Key(kind, source), key -> {
            List<Condition> conditions = ExpressionCompiler.compile(key.kind(), key.source());
            budget.keepPatterns(
                    conditions.stream()
                            .mapToLong(condition -> condition.costs().patternSteps())
                            .sum(),
                    stage.stageKey());
            return conditions;
        });
    }

    private record Key(ExpressionKind kind, String source) {}
}
