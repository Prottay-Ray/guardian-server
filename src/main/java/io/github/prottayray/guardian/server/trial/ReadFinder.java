package io.github.prottayray.guardian.server.trial;

import dev.cel.common.ast.CelConstant;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

// Finds the fields that an expression reads, such as request.body.amount.
final class ReadFinder {

    private static final Set<String> VARIABLES =
            Set.of(CelVariables.REQUEST, CelVariables.RESPONSE, CelVariables.CONTEXT);
    private static final String INDEX = "_[_]";
    private static final String IN = "@in";

    private final Set<FieldPath> found = new LinkedHashSet<>();

    private ReadFinder() {}

    static List<FieldPath> find(CelExpr expression) {
        ReadFinder finder = new ReadFinder();
        finder.visit(expression);
        return new ArrayList<>(finder.found);
    }

    // The field that the expression reads, or the value of the constant that it is.
    static Optional<Object> operandOf(CelExpr expression) {
        return pathOf(expression).map(Object.class::cast).or(() -> constantOf(expression));
    }

    private void visit(CelExpr expression) {
        Optional<FieldPath> path = pathOf(expression).or(() -> testedName(expression));
        if (path.isPresent()) {
            found.add(path.get());
        } else {
            ExpressionTree.childrenOf(expression).forEach(this::visit);
        }
    }

    private static Optional<FieldPath> pathOf(CelExpr expression) {
        return switch (expression.exprKind().getKind()) {
            case IDENT ->
                Optional.of(expression.ident().name())
                        .filter(VARIABLES::contains)
                        .map(name -> new FieldPath(List.of(name)));
            case SELECT ->
                pathOf(expression.select().operand())
                        .map(path -> path.with(expression.select().field()));
            case CALL -> INDEX.equals(expression.call().function()) ? join(expression, 0, 1) : Optional.empty();
            default -> Optional.empty();
        };
    }

    // As in 'x-shop' in request.headers.
    private static Optional<FieldPath> testedName(CelExpr expression) {
        boolean isTest = expression.exprKind().getKind() == Kind.CALL
                && IN.equals(expression.call().function());
        return isTest ? join(expression, 1, 0) : Optional.empty();
    }

    private static Optional<FieldPath> join(CelExpr call, int container, int key) {
        List<CelExpr> operands = ExpressionTree.operandsOf(call.call());
        return pathOf(operands.get(container))
                .flatMap(path -> constantOf(operands.get(key)).map(path::with));
    }

    private static Optional<Object> constantOf(CelExpr expression) {
        if (expression.exprKind().getKind() != Kind.CONSTANT) {
            return Optional.empty();
        }
        CelConstant constant = expression.constant();
        return switch (constant.getKind()) {
            case STRING_VALUE -> Optional.of(constant.stringValue());
            case INT64_VALUE -> Optional.of(constant.int64Value());
            default -> Optional.empty();
        };
    }
}
