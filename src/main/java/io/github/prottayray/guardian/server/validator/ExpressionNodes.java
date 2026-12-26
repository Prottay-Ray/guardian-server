package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelConstant;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.navigation.CelNavigableAst;
import dev.cel.common.navigation.CelNavigableExpr;
import java.util.Optional;
import java.util.stream.Stream;

// Reads the parts of a compiled expression.
final class ExpressionNodes {

    private static final String INDEX = "_[_]";

    private ExpressionNodes() {}

    static Stream<CelExpr> all(CelAbstractSyntaxTree ast) {
        return CelNavigableAst.fromAst(ast).getRoot().allNodes().map(CelNavigableExpr::expr);
    }

    // The name of a variable such as "context", or of a field such as "request.path", also when written as
    // request["path"].
    static Optional<String> referenceOf(CelExpr expression) {
        return switch (expression.exprKind().getKind()) {
            case IDENT -> Optional.of(expression.ident().name());
            case SELECT ->
                fieldOf(
                        expression.select().operand(),
                        Optional.of(expression.select().field()));
            case CALL ->
                INDEX.equals(expression.call().function())
                        ? fieldOf(
                                expression.call().args().get(0),
                                textOf(expression.call().args().get(1)))
                        : Optional.empty();
            default -> Optional.empty();
        };
    }

    // The field whose element an expression takes by its place, such as "request.segments" in request.segments[1].
    static Optional<String> listOf(CelExpr expression) {
        boolean isElement = expression.exprKind().getKind() == Kind.CALL
                && INDEX.equals(expression.call().function())
                && textOf(expression.call().args().get(1)).isEmpty();
        return isElement ? referenceOf(expression.call().args().get(0)) : Optional.empty();
    }

    static boolean isWholeNumber(CelExpr expression) {
        return expression.exprKind().getKind() == Kind.CONSTANT
                && expression.constant().getKind() == CelConstant.Kind.INT64_VALUE;
    }

    static Optional<String> textOf(CelExpr expression) {
        boolean isText = expression.exprKind().getKind() == Kind.CONSTANT
                && expression.constant().getKind() == CelConstant.Kind.STRING_VALUE;
        return isText ? Optional.of(expression.constant().stringValue()) : Optional.empty();
    }

    private static Optional<String> fieldOf(CelExpr operand, Optional<String> field) {
        return operand.exprKind().getKind() == Kind.IDENT
                ? field.map(name -> operand.ident().name() + "." + name)
                : Optional.empty();
    }
}
