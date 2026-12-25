package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import java.util.List;
import java.util.Optional;

// Has to come before anything compiles the patterns.
final class PatternSizeDetector {

    private static final long MOST_STEPS = 10_000;

    private PatternSizeDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        long steps = VariablePatternDetector.patternsOf(ast)
                .map(ExpressionNodes::textOf)
                .flatMap(Optional::stream)
                .mapToLong(PatternSize::estimate)
                .sum();
        return steps > MOST_STEPS
                ? List.of("The patterns of matches() are too large. A repetition such as {500} counts as 500 "
                        + "characters, and repetitions inside of each other multiply. All patterns of an expression "
                        + "together can have " + MOST_STEPS)
                : List.of();
    }
}
