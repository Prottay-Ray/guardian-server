package io.github.prottayray.guardian.server.trial;

import com.google.re2j.Pattern;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.runtime.CelEvaluationListener;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Measures the work of an expression by the values that it touches, because time would depend on the load of the
 * server. The SDK counts in the same way and has the same limit for one expression.
 */
final class WorkCounter implements CelEvaluationListener {

    private static final long MAX_PER_EXPRESSION = 7_000_000;
    private static final String MATCHES = "matches";
    // How the macros map and filter add to their result. CEL does not copy the list each time.
    private static final Set<String> COLLECTING_FUNCTIONS = Set.of("_+_", "_?_:_");

    private Costs costs = Costs.NONE;
    private long total;

    // The limit is for all conditions of an expression together, so the total stays.
    void startCounting(Costs newCosts) {
        costs = newCosts;
    }

    @Override
    public void callback(CelExpr expression, Object value) {
        total += costs.collectedLists.contains(expression.id())
                ? 1
                : ValueView.weightOf(value) * costs.patternSizes.getOrDefault(expression.id(), 1);
        if (isExceeded()) {
            throw new IllegalStateException("The expression needs too much work");
        }
    }

    // CEL can ignore an exception on one side of || or &&, so this has to be asked at the end.
    boolean isExceeded() {
        return total > MAX_PER_EXPRESSION;
    }

    long totalWork() {
        return total;
    }

    // What has to be known of an expression before it is evaluated.
    static final class Costs {

        static final Costs NONE = new Costs();

        private final Map<Long, Integer> patternSizes = new HashMap<>();
        private final Set<Long> collectedLists = new HashSet<>();

        private Costs() {}

        Costs(CelExpr expression) {
            inspect(expression, Set.of());
        }

        long patternSteps() {
            return patternSizes.values().stream().mapToLong(Integer::longValue).sum();
        }

        private void inspect(CelExpr expression, Set<String> accumulators) {
            Set<String> known = accumulators;
            if (expression.exprKind().getKind() == Kind.COMPREHENSION) {
                known = new HashSet<>(accumulators);
                known.add(expression.comprehension().accuVar());
            }
            if (isCall(expression) && MATCHES.equals(expression.call().function())) {
                List<CelExpr> operands = ExpressionTree.operandsOf(expression.call());
                String pattern = operands.get(1).constant().stringValue();
                patternSizes.put(operands.get(0).id(), Pattern.compile(pattern).programSize());
            }
            if (isCollecting(expression, known)) {
                collectedLists.add(expression.id());
            }
            for (CelExpr child : ExpressionTree.childrenOf(expression)) {
                inspect(child, known);
            }
        }

        private static boolean isCollecting(CelExpr expression, Set<String> accumulators) {
            if (expression.exprKind().getKind() == Kind.IDENT) {
                return accumulators.contains(expression.ident().name());
            }
            return isCall(expression)
                    && COLLECTING_FUNCTIONS.contains(expression.call().function())
                    && expression.call().args().stream().anyMatch(child -> isCollecting(child, accumulators));
        }

        private static boolean isCall(CelExpr expression) {
            return expression.exprKind().getKind() == Kind.CALL;
        }
    }
}
