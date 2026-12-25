package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelCall;
import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

// The SDK gives expressions the names of headers in lower case, so a header with another name is never there.
final class HeaderNameDetector {

    private static final Set<String> HEADERS = Set.of(CelVariables.REQUEST_HEADERS, CelVariables.RESPONSE_HEADERS);
    private static final String INDEX = "_[_]";
    private static final String IN = "@in";

    private HeaderNameDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        return ExpressionNodes.all(ast)
                .map(HeaderNameDetector::headerOf)
                .flatMap(Optional::stream)
                .filter(name -> !name.equals(lowerCase(name)))
                .distinct()
                .map(name -> "Names of headers are in lower case, so use \"" + lowerCase(name) + "\" instead of \""
                        + name + "\"")
                .toList();
    }

    private static Optional<String> headerOf(CelExpr expression) {
        return switch (expression.exprKind().getKind()) {
            case SELECT ->
                readsHeaders(expression.select().operand())
                        ? Optional.of(expression.select().field())
                        : Optional.empty();
            case CALL -> headerOf(expression.call());
            default -> Optional.empty();
        };
    }

    private static Optional<String> headerOf(CelCall call) {
        if (INDEX.equals(call.function()) && readsHeaders(call.args().get(0))) {
            return ExpressionNodes.textOf(call.args().get(1));
        }
        if (IN.equals(call.function()) && readsHeaders(call.args().get(1))) {
            return ExpressionNodes.textOf(call.args().get(0));
        }
        return Optional.empty();
    }

    private static boolean readsHeaders(CelExpr expression) {
        return ExpressionNodes.referenceOf(expression).filter(HEADERS::contains).isPresent();
    }

    private static String lowerCase(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
