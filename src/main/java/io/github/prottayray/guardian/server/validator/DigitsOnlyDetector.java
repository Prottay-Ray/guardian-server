package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelCall;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.navigation.CelNavigableAst;
import dev.cel.common.navigation.CelNavigableExpr;
import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/*
 * Finds a whole part of the path whose pattern fits nothing but digits, such as [0-9]+. Spring also reads a number from
 * +7 or 0x7, and a request that fits no stage is not checked. Letters are left alone, also those of a UUID: the same
 * patterns are right for the many IDs that are texts, and a warning there would mostly be wrong.
 */
final class DigitsOnlyDetector {

    private static final String NOT = "!_";
    private static final String START = "^";
    private static final String END = "$";

    private static final String DIGIT_CLASS = "\\\\d|\\[(?:[0-9]-[0-9]|[0-9]|\\\\d|\\[:digit:])+]";
    private static final Pattern VARIABLE_DIGIT = Pattern.compile(DIGIT_CLASS);
    // Everything that fits digits or nothing: they, how often they repeat, groups, alternatives, and both ends.
    private static final Pattern DIGITS_OR_NOTHING =
            Pattern.compile(DIGIT_CLASS + "|\\{[0-9]+(?:,[0-9]*)?}|[0-9]|\\((?:\\?(?::|P?<\\w+>))?|[)|*+?^$]");

    private DigitsOnlyDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        return CelNavigableAst.fromAst(ast)
                .getRoot()
                .allNodes()
                .filter(node -> node.getKind() == Kind.CALL && !isNegated(node))
                .map(node -> node.expr().call())
                .filter(call -> VariablePatternDetector.MATCHES.equals(call.function()))
                .flatMap(DigitsOnlyDetector::partsOf)
                .filter(DigitsOnlyDetector::fitsOnlyDigits)
                .map(DigitsOnlyDetector::explain)
                .distinct()
                .toList();
    }

    // A stage that leaves out the usual numbers gets the unusual ones.
    private static boolean isNegated(CelNavigableExpr node) {
        return Stream.iterate(node.parent(), Optional::isPresent, parent -> parent.flatMap(CelNavigableExpr::parent))
                .flatMap(Optional::stream)
                .anyMatch(parent -> parent.getKind() == Kind.CALL
                        && NOT.equals(parent.expr().call().function()));
    }

    // The patterns of whole parts of the path.
    private static Stream<String> partsOf(CelCall call) {
        CelExpr value = call.target().orElseGet(() -> call.args().get(0));
        String pattern =
                ExpressionNodes.textOf(VariablePatternDetector.patternOf(call)).orElse("");
        if (PathPlaceholderDetector.isPath(value)) {
            // What is before the first slash is not a whole part.
            return PatternSegment.split(pattern).stream().skip(1).map(PatternSegment::text);
        }
        boolean isPart = ExpressionNodes.listOf(value)
                .filter(CelVariables.REQUEST_SEGMENTS::equals)
                .isPresent();
        // Without its start, the pattern also fits +7.
        return isPart && pattern.startsWith(START) ? Stream.of(pattern) : Stream.empty();
    }

    private static boolean fitsOnlyDigits(String part) {
        return VARIABLE_DIGIT.matcher(part).find()
                && DIGITS_OR_NOTHING.matcher(part).replaceAll("").isEmpty();
    }

    private static String explain(String part) {
        String withoutStart = part.startsWith(START) ? part.substring(START.length()) : part;
        String digits = withoutStart.endsWith(END)
                ? withoutStart.substring(0, withoutStart.length() - END.length())
                : withoutStart;
        return "\"" + digits + "\" in the path only fits digits, but an application can also read a number from +7 or "
                + "0x7. Such a request would not be checked. Use [^/]+ instead";
    }
}
