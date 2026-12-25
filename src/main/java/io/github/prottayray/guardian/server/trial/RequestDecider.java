package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// Decides about one request as the SDK does.
final class RequestDecider {

    private final RunRules rules;
    private final ExpressionEvaluator evaluator;
    private final Map<String, Object> request;
    private final long now;

    RequestDecider(RunRules rules, ExpressionEvaluator evaluator, Map<String, Object> request, long now) {
        this.rules = rules;
        this.evaluator = evaluator;
        this.request = request;
        this.now = now;
    }

    // The run is null when the request has none.
    Decision decide(StageMatches matches, @Nullable RunState run) {
        if (matches.hasFailure()) {
            return Decision.blocked(null, TrialRule.MATCHER);
        }
        List<StageNode> stages = matches.stages();
        if (stages.isEmpty()) {
            return matches.broken().stream()
                    .findFirst()
                    .map(stage -> Decision.impossible(stage, TrialRule.MATCHER))
                    .orElse(Decision.NO_STAGE);
        }
        Optional<StageNode> unfinished = stages.stream()
                .filter(stage -> RunRules.policyOf(stage) == null)
                .findFirst();
        if (unfinished.isPresent()) {
            return Decision.impossible(unfinished.get(), TrialRule.RESOLUTION);
        }
        List<StageNode> candidates = run == null
                ? List.of()
                : stages.stream().filter(rules::canUseCookie).toList();
        return candidates.isEmpty() ? decideWithoutRun(stages) : decideWithRun(stages, candidates, run);
    }

    private Decision decideWithoutRun(List<StageNode> stages) {
        return stages.stream()
                .filter(stage -> RunRules.policyOf(stage).usesLookup())
                .findFirst()
                .map(stage -> Decision.impossible(stage, TrialRule.RESOLUTION))
                .or(() -> startNewRun(stages))
                .orElseGet(() -> Decision.blocked(stages.get(0), TrialRule.RUN));
    }

    private Decision decideWithRun(List<StageNode> stages, List<StageNode> candidates, RunState run) {
        Decision first = null;
        for (StageNode stage : inOrder(candidates, run)) {
            Decision decision = check(stage, run);
            if (decision.isAllowed() || decision.cannotBeTried()) {
                return decision;
            }
            first = first == null ? decision : first;
        }
        Decision problem = first;
        return startNewRun(stages)
                .or(() -> Optional.ofNullable(problem))
                .orElseGet(() -> Decision.blocked(stages.get(0), TrialRule.RUN));
    }

    // Those that can follow now come first. A first stage that cannot follow starts a new run instead.
    private List<StageNode> inOrder(List<StageNode> candidates, RunState run) {
        List<StageNode> ordered = new ArrayList<>(
                candidates.stream().filter(stage -> rules.canFollow(run, stage)).toList());
        candidates.stream()
                .filter(stage -> !rules.canFollow(run, stage) && !RunRules.startsRun(stage))
                .forEach(ordered::add);
        return ordered;
    }

    private Optional<Decision> startNewRun(List<StageNode> stages) {
        return stages.stream().filter(RunRules::startsRun).findFirst().map(stage -> check(stage, null));
    }

    private Decision check(StageNode stage, @Nullable RunState run) {
        Optional<TrialRule> problem = run == null ? Optional.empty() : rules.findProblem(run, stage, now);
        if (problem.isPresent()) {
            return new Decision(stage, run, problem.get(), false, null);
        }
        if (stage.validatorOrDefault().requestValidator() == null) {
            return new Decision(stage, run, null, false, null);
        }
        Map<String, Object> variables = new HashMap<>(request);
        variables.put(CelVariables.CONTEXT, run == null ? Map.of() : run.context());
        Evaluation evaluation = evaluator
                .evaluate(stage, ExpressionKind.REQUEST_VALIDATOR, variables)
                .map(result -> evaluator.explain(stage, ExpressionKind.REQUEST_VALIDATOR, variables, result))
                .orElse(null);
        boolean passes = evaluation != null && evaluation.is(EvaluationResult.TRUE);
        return new Decision(stage, run, passes ? null : TrialRule.REQUEST_CHECK, evaluation == null, evaluation);
    }
}
