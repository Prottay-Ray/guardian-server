package io.github.prottayray.guardian.server.trial;

import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelCall;
import dev.cel.common.ast.CelExpr.CelComprehension;
import java.util.List;
import java.util.stream.Stream;

final class ExpressionTree {

    private ExpressionTree() {}

    static List<CelExpr> childrenOf(CelExpr expression) {
        return switch (expression.exprKind().getKind()) {
            case SELECT -> List.of(expression.select().operand());
            case CALL -> operandsOf(expression.call());
            case LIST -> expression.list().elements();
            case MAP ->
                expression.map().entries().stream()
                        .flatMap(entry -> Stream.of(entry.key(), entry.value()))
                        .toList();
            case COMPREHENSION -> childrenOf(expression.comprehension());
            default -> List.of();
        };
    }

    // text.matches(pattern) and matches(text, pattern) have the same operands.
    static List<CelExpr> operandsOf(CelCall call) {
        return Stream.concat(call.target().stream(), call.args().stream()).toList();
    }

    private static List<CelExpr> childrenOf(CelComprehension loop) {
        return List.of(loop.iterRange(), loop.accuInit(), loop.loopCondition(), loop.loopStep(), loop.result());
    }
}
