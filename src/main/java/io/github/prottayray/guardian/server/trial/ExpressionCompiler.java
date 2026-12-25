package io.github.prottayray.guardian.server.trial;

import dev.cel.common.CelValidationException;
import dev.cel.runtime.CelEvaluationException;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.validator.ExpressionChecker;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// Compiles the parts of an expression that && joins, so that an answer can say which of them failed.
final class ExpressionCompiler {

    private ExpressionCompiler() {}

    // Empty when the expression has a mistake.
    static List<Condition> compile(ExpressionKind kind, String source) {
        if (!ExpressionChecker.isValid(kind, source)) {
            return List.of();
        }
        return compile(kind, source, ConditionSplitter.split(source))
                .or(() -> compile(kind, source, List.of(ConditionSplitter.whole(source))))
                .orElseThrow(() -> new IllegalStateException("A valid expression does not compile"));
    }

    private static Optional<List<Condition>> compile(ExpressionKind kind, String source, List<Section> sections) {
        try {
            List<Condition> conditions = new ArrayList<>();
            for (Section section : sections) {
                conditions.add(Condition.compile(kind, source, section));
            }
            return Optional.of(conditions);
        } catch (CelValidationException | CelEvaluationException exception) {
            return Optional.empty();
        }
    }
}
