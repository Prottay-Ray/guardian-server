package io.github.prottayray.guardian.server.trial;

import dev.cel.common.CelValidationException;
import dev.cel.runtime.CelEvaluationException;
import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.ExpressionPart;
import io.github.prottayray.guardian.server.model.ExpressionRead;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.validator.ExpressionChecker;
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
            case REQUEST_VALIDATOR -> stage.validatorOrDefault().requestValidator();
            case RESPONSE_VALIDATOR -> stage.validatorOrDefault().responseValidator();
            default -> throw new IllegalArgumentException("Not a condition: " + kind);
        };
    }

    // Empty when the expression has a mistake.
    Optional<Evaluation> evaluate(StageNode stage, ExpressionKind kind, Map<String, ?> variables) {
        List<Condition> conditions = conditionsOf(stage, kind);
        return conditions.isEmpty() ? Optional.empty() : Optional.of(evaluate(stage, conditions, variables));
    }

    // Separate, because only a few of many evaluations are shown.
    Evaluation explain(StageNode stage, ExpressionKind kind, Map<String, ?> variables, Evaluation evaluation) {
        List<Condition> conditions = conditionsOf(stage, kind);
        List<ExpressionPart> parts = new ArrayList<>();
        int remaining = MAX_READS;
        for (int index = 0; index < conditions.size(); index++) {
            ExpressionPart part = evaluation.parts().get(index);
            List<ExpressionRead> reads = part.result() == EvaluationResult.NOT_NEEDED
                    ? List.of()
                    : conditions.get(index).reads().stream()
                            .limit(remaining)
                            .map(path -> ValueReader.read(path, variables))
                            .toList();
            remaining -= reads.size();
            parts.add(new ExpressionPart(part.start(), part.end(), part.result(), reads));
        }
        return new Evaluation(evaluation.result(), parts);
    }

    private Evaluation evaluate(StageNode stage, List<Condition> conditions, Map<String, ?> variables) {
        Map<String, Object> views = new HashMap<>();
        variables.forEach((name, value) -> views.put(name, ValueView.of(value)));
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

    private List<Condition> conditionsOf(StageNode stage, ExpressionKind kind) {
        return compiled.computeIfAbsent(new Key(kind, sourceOf(stage, kind)), key -> {
            List<Condition> conditions = compile(key);
            budget.keepPatterns(
                    conditions.stream()
                            .mapToLong(condition -> condition.costs().patternSteps())
                            .sum(),
                    stage.stageKey());
            return conditions;
        });
    }

    private static List<Condition> compile(Key key) {
        if (!ExpressionChecker.isValid(key.kind(), key.source())) {
            return List.of();
        }
        return compile(key, ConditionSplitter.split(key.source()))
                .or(() -> compile(key, List.of(ConditionSplitter.whole(key.source()))))
                .orElseThrow(() -> new IllegalStateException("A valid expression does not compile"));
    }

    private static Optional<List<Condition>> compile(Key key, List<Section> sections) {
        try {
            List<Condition> conditions = new ArrayList<>();
            for (Section section : sections) {
                conditions.add(Condition.compile(key.kind(), key.source(), section));
            }
            return Optional.of(conditions);
        } catch (CelValidationException | CelEvaluationException exception) {
            return Optional.empty();
        }
    }

    private record Key(ExpressionKind kind, String source) {}
}
