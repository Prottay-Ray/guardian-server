package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.CelException;
import dev.cel.common.CelValidationException;
import dev.cel.common.types.CelType;
import dev.cel.common.types.ListType;
import dev.cel.common.types.MapType;
import dev.cel.common.types.SimpleType;
import dev.cel.compiler.CelCompiler;
import dev.cel.compiler.CelCompilerBuilder;
import dev.cel.compiler.CelCompilerFactory;
import dev.cel.parser.CelStandardMacro;
import dev.cel.runtime.CelEvaluationException;
import dev.cel.runtime.CelRuntime;
import dev.cel.runtime.CelRuntimeFactory;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ExpressionChecker {

    private static final Map<ExpressionKind, CelCompiler> COMPILERS = Arrays.stream(ExpressionKind.values())
            .collect(Collectors.toMap(Function.identity(), ExpressionChecker::createCompiler));

    private static final CelRuntime RUNTIME =
            CelRuntimeFactory.plannerRuntimeBuilder().build();

    private ExpressionChecker() {}

    // Without the rules of Guardian, for an expression that has passed them.
    public static CelAbstractSyntaxTree compile(ExpressionKind kind, String source) throws CelValidationException {
        return Lookup.require(COMPILERS, kind).compile(source).getAst();
    }

    public static boolean isValid(ExpressionKind kind, String source) {
        return check(kind, source).isValid();
    }

    static ExpressionResult check(ExpressionKind kind, String source) {
        if (source.length() > Limits.EXPRESSION_LENGTH) {
            return ExpressionResult.invalid("The expression has more than " + Limits.EXPRESSION_LENGTH + " characters");
        }
        try {
            CelAbstractSyntaxTree ast =
                    Lookup.require(COMPILERS, kind).compile(source).getAst();
            List<String> tooLarge = PatternSizeDetector.detect(ast);
            if (!tooLarge.isEmpty()) {
                return ExpressionResult.invalid(tooLarge);
            }
            // The SDK does the same before it uses a version. Only this step finds an invalid regular expression.
            RUNTIME.createProgram(ast);
            return check(kind, ast);
        } catch (CelValidationException exception) {
            String message = messageOf(exception);
            return ExpressionResult.invalid(message + TypeMixHint.of(message) + "\nThis expression can read "
                    + kind.getVariables().stream().sorted().collect(Collectors.joining(", ")));
        } catch (CelEvaluationException exception) {
            return ExpressionResult.invalid(messageOf(exception));
        }
    }

    private static String messageOf(CelException exception) {
        return Objects.requireNonNullElse(exception.getMessage(), "The expression is not valid");
    }

    private static ExpressionResult check(ExpressionKind kind, CelAbstractSyntaxTree ast) {
        CelType resultType = ast.getResultType();
        if (!returnsExpectedType(kind, resultType)) {
            String expected = kind.isPredicate() ? "true or false" : "a map such as " + exampleOf(kind);
            return ExpressionResult.invalid(
                    "The expression must return " + expected + " but returns " + resultType.name());
        }
        Set<String> references = ExpressionNodes.all(ast)
                .map(ExpressionNodes::referenceOf)
                .flatMap(Optional::stream)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> mistakes = Stream.of(
                        UnknownFieldDetector.detect(references),
                        ImpossibleComparisonDetector.detect(ast),
                        PathPlaceholderDetector.detect(ast),
                        PatternPlaceholderDetector.detect(ast),
                        HeaderNameDetector.detect(ast),
                        VariablePatternDetector.detect(ast))
                .flatMap(List::stream)
                .toList();
        if (!mistakes.isEmpty()) {
            return ExpressionResult.invalid(mistakes);
        }
        ExpressionResult result = kind.isPredicate() ? ExpressionResult.valid() : GroupExtractor.extract(ast.getExpr());
        // Only a request that fits no stage goes through without a check. Other expressions refuse what does not fit.
        List<String> warnings = kind == ExpressionKind.REQUEST_MATCHER ? DigitsOnlyDetector.detect(ast) : List.of();
        return result.reading(references).warning(warnings);
    }

    private static String exampleOf(ExpressionKind kind) {
        return kind == ExpressionKind.INDEX_PARAMS
                ? "{\"payment\": [context.paymentId]}"
                : "{\"payment\": [request.body.paymentId]}";
    }

    private static boolean returnsExpectedType(ExpressionKind kind, CelType type) {
        if (kind.isPredicate()) {
            return type.equals(SimpleType.BOOL);
        }
        return type instanceof MapType map
                && Set.of(SimpleType.STRING, SimpleType.DYN).contains(map.keyType())
                && (map.valueType() instanceof ListType || map.valueType().equals(SimpleType.DYN));
    }

    private static CelCompiler createCompiler(ExpressionKind kind) {
        CelCompilerBuilder builder =
                CelCompilerFactory.standardCelCompilerBuilder().setStandardMacros(CelStandardMacro.STANDARD_MACROS);
        kind.getVariables()
                .forEach(variable -> builder.addVar(variable, MapType.create(SimpleType.STRING, SimpleType.DYN)));
        return builder.build();
    }
}
