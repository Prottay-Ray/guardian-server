package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelCall;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/*
 * Finds paths such as /orders/:id. Other tools fill in such a part, but an expression compares the text as it is. So the
 * stage would never get a request, and nothing would protect the real one.
 */
final class PathPlaceholderDetector {

    // How much of the path a text has to be, which decides where its pattern is anchored.
    private enum Comparison {
        WHOLE("^", "$"),
        START("^", ""),
        END("", "$"),
        PART("", "");

        private final String before;
        private final String after;

        Comparison(String before, String after) {
            this.before = before;
            this.after = after;
        }

        // The text before the first slash can be the end of a longer segment.
        boolean beginsInsideOfSegment() {
            return before.isEmpty();
        }
    }

    private static final Map<String, Comparison> OPERATORS = Map.of("_==_", Comparison.WHOLE, "_!=_", Comparison.WHOLE);
    private static final Map<String, Comparison> METHODS =
            Map.of("startsWith", Comparison.START, "endsWith", Comparison.END, "contains", Comparison.PART);
    private static final String IN = "@in";

    private static final Pattern PLACEHOLDER =
            Pattern.compile(":[A-Za-z_][A-Za-z0-9_-]*[?*+]?|\\*{1,2}[A-Za-z0-9_-]*|\\{.*}|<.+>");
    private static final Pattern SEVERAL_SEGMENTS = Pattern.compile("\\*\\*.*|\\*.+|:.+[*+]|\\{\\*.*}");
    private static final Pattern SPECIAL = Pattern.compile("[.*+?^${}()|\\[\\]\\\\]");
    private static final String SLASH = "/";

    private PathPlaceholderDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        return ExpressionNodes.all(ast)
                .filter(expression -> expression.exprKind().getKind() == Kind.CALL)
                .flatMap(expression -> explain(expression.call()))
                .distinct()
                .toList();
    }

    private static Stream<String> explain(CelCall call) {
        if (OPERATORS.containsKey(call.function())) {
            CelExpr left = call.args().get(0);
            CelExpr right = call.args().get(1);
            Stream<CelExpr> texts = Stream.concat(
                    isPath(left) ? Stream.of(right) : Stream.empty(), isPath(right) ? Stream.of(left) : Stream.empty());
            return explain(texts, OPERATORS.get(call.function()));
        }
        if (IN.equals(call.function()) && isPath(call.args().get(0))) {
            CelExpr list = call.args().get(1);
            return list.exprKind().getKind() == Kind.LIST
                    ? explain(list.list().elements().stream(), Comparison.WHOLE)
                    : Stream.empty();
        }
        boolean isAboutPath = METHODS.containsKey(call.function())
                && call.target().filter(PathPlaceholderDetector::isPath).isPresent();
        return isAboutPath ? explain(call.args().stream(), Lookup.require(METHODS, call.function())) : Stream.empty();
    }

    private static Stream<String> explain(Stream<CelExpr> values, Comparison comparison) {
        return values.map(ExpressionNodes::textOf)
                .flatMap(Optional::stream)
                .flatMap(text -> explain(text, comparison).stream());
    }

    private static Optional<String> explain(String text, Comparison comparison) {
        List<String> segments = List.of(text.split(SLASH, -1));
        return segments.stream()
                .skip(comparison.beginsInsideOfSegment() ? 1 : 0)
                .filter(PathPlaceholderDetector::isPlaceholder)
                .findFirst()
                .map(segment -> "\"" + segment + "\" in the path \"" + text
                        + "\" only fits a request with exactly this " + "text. " + adviceFor(segments, comparison));
    }

    private static String adviceFor(List<String> segments, Comparison comparison) {
        String condition = "request.path.matches(\"" + patternOf(segments, comparison) + "\")";
        boolean fitsField =
                segments.stream().noneMatch(segment -> isPlaceholder(segment) && isForSeveralSegments(segment));
        return fitsField
                ? "For a part that changes, write {} in the path field of the console, or " + condition
                        + " in an expression"
                : "For several parts that change, write " + condition;
    }

    // As the console writes it for {}. The backslash is doubled, because the pattern is a text in an expression.
    private static String patternOf(List<String> segments, Comparison comparison) {
        return segments.stream()
                .map(PathPlaceholderDetector::patternOf)
                .collect(Collectors.joining(SLASH, comparison.before, comparison.after));
    }

    private static String patternOf(String segment) {
        if (isPlaceholder(segment)) {
            return patternFor(segment);
        }
        return SPECIAL.matcher(segment).replaceAll("\\\\\\\\$0").replace("\"", "\\\"");
    }

    static String patternFor(String placeholder) {
        return isForSeveralSegments(placeholder) ? ".+" : "[^/]+";
    }

    static boolean isForSeveralSegments(String placeholder) {
        return SEVERAL_SEGMENTS.matcher(placeholder).matches();
    }

    private static boolean isPlaceholder(String segment) {
        return PLACEHOLDER.matcher(segment).matches();
    }

    static boolean isPath(CelExpr expression) {
        return ExpressionNodes.referenceOf(expression)
                .filter(CelVariables.REQUEST_PATH::equals)
                .isPresent();
    }
}
