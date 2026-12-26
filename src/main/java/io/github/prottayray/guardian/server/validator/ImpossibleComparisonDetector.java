package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

// Finds comparisons that are never true, because the SDK gives expressions the values that Spring gives to handlers.
final class ImpossibleComparisonDetector {

    private static final String EQUALS = "_==_";
    private static final String ROOT = "/";

    private ImpossibleComparisonDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        return ExpressionNodes.all(ast)
                .filter(expression -> expression.exprKind().getKind() == Kind.CALL
                        && EQUALS.equals(expression.call().function()))
                .map(expression -> expression.call().args())
                .flatMap(sides -> Stream.of(explain(sides.get(0), sides.get(1)), explain(sides.get(1), sides.get(0))))
                .flatMap(Optional::stream)
                .distinct()
                .toList();
    }

    private static Optional<String> explain(CelExpr field, CelExpr value) {
        if (ExpressionNodes.isWholeNumber(value)
                && ExpressionNodes.listOf(field)
                        .filter(CelVariables.REQUEST_SEGMENTS::equals)
                        .isPresent()) {
            long number = value.constant().int64Value();
            return Optional.of("The parts of request.segments are texts, so compare with \"" + number
                    + "\" instead of the number");
        }
        String name = ExpressionNodes.referenceOf(field).orElse("");
        String text = ExpressionNodes.textOf(value).orElse("");
        if (CelVariables.REQUEST_METHOD.equals(name) && "HEAD".equalsIgnoreCase(text)) {
            return Optional.of("request.method is never HEAD, because a HEAD request appears as GET");
        }
        if (CelVariables.REQUEST_METHOD.equals(name) && !text.equals(text.toUpperCase(Locale.ROOT))) {
            return Optional.of(
                    "request.method is always in upper case, so compare it with " + text.toUpperCase(Locale.ROOT));
        }
        return CelVariables.REQUEST_PATH.equals(name) ? explainPath(text) : Optional.empty();
    }

    private static Optional<String> explainPath(String text) {
        List<String> segments = List.of(text.split(ROOT, -1));
        if (segments.contains(".") || segments.contains("..")) {
            return Optional.of("request.path never contains . or .. between slashes, so compare it with the path that "
                    + "they lead to");
        }
        if (text.contains("//")) {
            return Optional.of("request.path never contains two slashes in a row, because they count as one, so "
                    + "compare it with the path with one");
        }
        if (text.endsWith(ROOT) && !ROOT.equals(text)) {
            return Optional.of("request.path never ends with a slash, so compare it with the path without one");
        }
        return Optional.empty();
    }
}
