package io.github.prottayray.guardian.server.validator;

import dev.cel.common.ast.CelConstant;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import java.util.LinkedHashMap;
import java.util.Map;

final class GroupExtractor {

    private GroupExtractor() {}

    static ExpressionResult extract(CelExpr root) {
        if (root.exprKind().getKind() != Kind.MAP
                || !root.map().entries().stream().allMatch(GroupExtractor::isLiteral)) {
            return ExpressionResult.valid();
        }
        Map<String, Integer> groups = new LinkedHashMap<>();
        for (CelExpr.CelMap.Entry entry : root.map().entries()) {
            String name = entry.key().constant().stringValue();
            int size = entry.value().list().elements().size();
            if (name.isBlank() || size == 0) {
                return ExpressionResult.invalid("Every group needs a name and at least one value");
            }
            if (groups.put(name, size) != null) {
                return ExpressionResult.invalid("The group \"" + name + "\" is there more than once");
            }
        }
        return groups.isEmpty()
                ? ExpressionResult.invalid("At least one group is required")
                : ExpressionResult.withGroups(groups);
    }

    private static boolean isLiteral(CelExpr.CelMap.Entry entry) {
        return entry.key().exprKind().getKind() == Kind.CONSTANT
                && entry.key().constant().getKind() == CelConstant.Kind.STRING_VALUE
                && entry.value().exprKind().getKind() == Kind.LIST;
    }
}
