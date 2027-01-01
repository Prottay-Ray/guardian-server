package io.github.prottayray.guardian.server.trial;

import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/*
 * The places where an expression compares or joins two values, each of which is a field or a constant. CEL never
 * converts: "7" == 7 is false, and "/trips/" + 7 fails. Neither says why, and both look right to whoever wrote them.
 */
record MixedOperands(List<Pair> pairs) {

    private static final Set<String> OPERATORS = Set.of("_==_", "_!=_", "_+_", "_<_", "_<=_", "_>_", "_>=_");

    static MixedOperands find(CelExpr expression) {
        List<Pair> pairs = new ArrayList<>();
        collect(expression, pairs);
        return new MixedOperands(List.copyOf(pairs));
    }

    boolean mixTextAndNumber(Map<String, ?> variables) {
        return pairs.stream().anyMatch(pair -> {
            Object left = valueOf(pair.left(), variables);
            Object right = valueOf(pair.right(), variables);
            return left instanceof String && right instanceof Number
                    || left instanceof Number && right instanceof String;
        });
    }

    private static void collect(CelExpr expression, List<Pair> pairs) {
        if (expression.exprKind().getKind() == Kind.CALL
                && OPERATORS.contains(expression.call().function())) {
            List<CelExpr> operands = ExpressionTree.operandsOf(expression.call());
            Optional<Object> left = ReadFinder.operandOf(operands.get(0));
            Optional<Object> right = ReadFinder.operandOf(operands.get(1));
            if (left.isPresent() && right.isPresent()) {
                pairs.add(new Pair(left.get(), right.get()));
            }
        }
        ExpressionTree.childrenOf(expression).forEach(child -> collect(child, pairs));
    }

    private static @Nullable Object valueOf(Object operand, Map<String, ?> variables) {
        return operand instanceof FieldPath path ? ValueReader.valueOf(path, variables) : operand;
    }

    // Each is a FieldPath or the value of a constant.
    record Pair(Object left, Object right) {}
}
