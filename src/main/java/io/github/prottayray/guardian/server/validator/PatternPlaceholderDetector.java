package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelCall;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/*
 * Finds the placeholders of PathPlaceholderDetector in the patterns of matches(), such as ^/orders/:id$. Only a whole
 * segment counts that fits nothing but this text. Whatever can be a real regular expression is left alone, and so is
 * everything that the console writes for its path field.
 */
final class PatternPlaceholderDetector {

    private static final String MATCHES = "matches";
    private static final String END = "$";

    private static final Pattern PLACEHOLDER = Pattern.compile(
            ":[A-Za-z_][\\w-]*[?*+]?|\\*{1,2}|\\*[A-Za-z_][\\w-]*|\\{[^{}]+(?:\\{[^{}]*}[^{}]*)?}|<[^<>]+>");
    private static final Pattern ESCAPED = Pattern.compile("\\\\([^A-Za-z0-9])");
    private static final Pattern SPECIAL = Pattern.compile("[.*+?^${}()|\\[\\]\\\\]");
    // Not a repetition, because it has no number. So it stands for itself, also without backslashes.
    private static final Pattern NAME_IN_BRACES = Pattern.compile("\\{[A-Za-z_][\\w-]*}");
    // The slash before it can be missing or repeated, so the segment before may go on. At the end, it cannot.
    private static final Pattern REPEATED_SLASH = Pattern.compile("(?!\\?\\$$)(?:[?*]|\\{\\d).*", Pattern.DOTALL);

    private PatternPlaceholderDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        return ExpressionNodes.all(ast)
                .filter(expression -> expression.exprKind().getKind() == Kind.CALL)
                .map(CelExpr::call)
                .filter(call -> MATCHES.equals(call.function()))
                .flatMap(call -> patternOfPath(call).stream())
                .flatMap(pattern -> explain(pattern).stream())
                .distinct()
                .toList();
    }

    // Both request.path.matches(pattern) and matches(request.path, pattern).
    private static Optional<String> patternOfPath(CelCall call) {
        List<CelExpr> values =
                Stream.concat(call.target().stream(), call.args().stream()).toList();
        return PathPlaceholderDetector.isPath(values.get(0)) ? ExpressionNodes.textOf(values.get(1)) : Optional.empty();
    }

    private static Optional<String> explain(String pattern) {
        List<PatternSegment> segments = PatternSegment.split(pattern);
        List<Optional<String>> placeholders = IntStream.range(0, segments.size())
                .mapToObj(index -> placeholderAt(segments, index))
                .toList();
        return placeholders.stream().flatMap(Optional::stream).findFirst().map(first -> {
            String advice = PathPlaceholderDetector.isForSeveralSegments(first)
                    ? "For several parts that change, write .+ instead"
                    : "For a part that changes, write [^/]+ instead";
            return "\"" + first + "\" in the pattern \"" + pattern + "\" only fits a request with exactly this text. "
                    + advice + ", as in request.path.matches(\"" + quote(replace(segments, placeholders)) + "\")";
        });
    }

    // What is before the first slash is not a whole segment.
    private static Optional<String> placeholderAt(List<PatternSegment> segments, int index) {
        boolean isLast = index == segments.size() - 1;
        if (index == 0
                || !isLast
                        && REPEATED_SLASH
                                .matcher(segments.get(index + 1).text())
                                .matches()) {
            return Optional.empty();
        }
        String text = segments.get(index).text();
        return literalOf(isLast && text.endsWith(END) ? withoutEnd(text) : text)
                .filter(literal -> PLACEHOLDER.matcher(literal).matches());
    }

    // The only text that this part of a pattern fits, when there is just one.
    private static Optional<String> literalOf(String text) {
        boolean isLiteral = NAME_IN_BRACES.matcher(text).matches()
                || !SPECIAL.matcher(ESCAPED.matcher(text).replaceAll("")).find();
        return isLiteral ? Optional.of(ESCAPED.matcher(text).replaceAll("$1")) : Optional.empty();
    }

    private static String replace(List<PatternSegment> segments, List<Optional<String>> placeholders) {
        StringBuilder pattern = new StringBuilder();
        for (int index = 0; index < segments.size(); index++) {
            String text = segments.get(index).text();
            pattern.append(segments.get(index).slash())
                    .append(placeholders
                            .get(index)
                            .map(placeholder ->
                                    PathPlaceholderDetector.patternFor(placeholder) + (text.endsWith(END) ? END : ""))
                            .orElse(text));
        }
        return pattern.toString();
    }

    private static String withoutEnd(String text) {
        return text.substring(0, text.length() - END.length());
    }

    // As a text in an expression.
    private static String quote(String pattern) {
        return pattern.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
