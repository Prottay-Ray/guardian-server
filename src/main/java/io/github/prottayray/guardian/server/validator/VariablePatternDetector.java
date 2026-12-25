package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelCall;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import java.util.List;
import java.util.stream.Stream;

// A caller could send a pattern that takes very long, so the SDK refuses a version that reads one from a request.
final class VariablePatternDetector {

    private static final String MATCHES = "matches";

    private VariablePatternDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        boolean isVariable = patternsOf(ast)
                .anyMatch(pattern -> ExpressionNodes.textOf(pattern).isEmpty());
        return isVariable
                ? List.of("The pattern of matches() must be a text in the expression itself, such as "
                        + "request.path.matches(\"^/bookings/[0-9]+$\"). Use ==, startsWith() or contains() to compare "
                        + "with a value of the request or the context")
                : List.of();
    }

    static Stream<CelExpr> patternsOf(CelAbstractSyntaxTree ast) {
        return ExpressionNodes.all(ast)
                .filter(expression -> expression.exprKind().getKind() == Kind.CALL)
                .map(CelExpr::call)
                .filter(call -> MATCHES.equals(call.function()))
                .map(VariablePatternDetector::patternOf);
    }

    // Last in both text.matches(pattern) and matches(text, pattern).
    private static CelExpr patternOf(CelCall call) {
        return call.args().get(call.args().size() - 1);
    }
}
