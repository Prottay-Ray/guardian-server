package io.github.prottayray.guardian.server.trial;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.CelOptions;
import dev.cel.common.CelValidationException;
import dev.cel.runtime.CelEvaluationException;
import dev.cel.runtime.CelRuntime;
import dev.cel.runtime.CelRuntimeFactory;
import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.model.ExpressionPart;
import io.github.prottayray.guardian.server.validator.ExpressionChecker;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// One of the conditions that && joins in an expression.
record Condition(
        Section section,
        CelRuntime.Program program,
        WorkCounter.Costs costs,
        List<FieldPath> reads,
        MixedOperands operands) {

    // The same as in the SDK. Ends loops that read almost nothing.
    private static final int MAX_LOOP_ITERATIONS = 10_000;
    private static final CelRuntime RUNTIME = CelRuntimeFactory.plannerRuntimeBuilder()
            .setOptions(CelOptions.current()
                    .comprehensionMaxIterations(MAX_LOOP_ITERATIONS)
                    .build())
            .build();

    static Condition compile(ExpressionKind kind, String source, Section section)
            throws CelValidationException, CelEvaluationException {
        CelAbstractSyntaxTree tree = ExpressionChecker.compile(kind, source.substring(section.start(), section.end()));
        return new Condition(
                section,
                RUNTIME.createProgram(tree),
                new WorkCounter.Costs(tree.getExpr()),
                ReadFinder.find(tree.getExpr()),
                MixedOperands.find(tree.getExpr()));
    }

    // The message of CEL can contain values, so nothing is logged.
    Optional<Object> calculate(Map<String, Object> views, WorkCounter counter) {
        counter.startCounting(costs);
        try {
            Object result = program.trace(views, counter);
            return counter.isExceeded() ? Optional.empty() : Optional.ofNullable(result);
        } catch (CelEvaluationException exception) {
            return Optional.empty();
        }
    }

    EvaluationResult evaluate(Map<String, Object> views, WorkCounter counter) {
        Object result = calculate(views, counter).orElse(null);
        if (!(result instanceof Boolean isTrue)) {
            return EvaluationResult.ERROR;
        }
        return isTrue ? EvaluationResult.TRUE : EvaluationResult.FALSE;
    }

    ExpressionPart partWith(EvaluationResult result) {
        return new ExpressionPart(section.start(), section.end(), result, List.of(), false);
    }
}
