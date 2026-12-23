package io.github.prottayray.guardian.server.validator;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.navigation.CelNavigableAst;
import dev.cel.common.navigation.CelNavigableExpr;
import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.List;
import java.util.Map;
import java.util.Set;

// The variables are dynamic maps, so CEL's own type checker would accept request.metod.
final class UnknownFieldDetector {

    private static final Map<String, Set<String>> KNOWN_FIELDS = Map.of(
            CelVariables.REQUEST, Set.of("method", "path", "headers", "query", "body", "route"),
            CelVariables.RESPONSE, Set.of("statusCode", "headers", "body"));

    private UnknownFieldDetector() {}

    static List<String> detect(CelAbstractSyntaxTree ast) {
        return CelNavigableAst.fromAst(ast)
                .getRoot()
                .allNodes()
                .map(CelNavigableExpr::expr)
                .filter(expr -> expr.exprKind().getKind() == Kind.SELECT)
                .map(CelExpr::select)
                .filter(UnknownFieldDetector::isUnknown)
                .map(select -> "Unknown field " + select.operand().ident().name() + "." + select.field())
                .distinct()
                .toList();
    }

    private static boolean isUnknown(CelExpr.CelSelect select) {
        if (select.operand().exprKind().getKind() != Kind.IDENT) {
            return false;
        }
        Set<String> knownFields = KNOWN_FIELDS.get(select.operand().ident().name());
        return knownFields != null && !knownFields.contains(select.field());
    }
}
