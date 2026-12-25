package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.LookupValues;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// Decides about one request as the SDK does.
final class RequestDecider {

    private final RunRules rules;
    private final ExpressionEvaluator evaluator;
    private final KnownRuns runs;
    private final Map<String, Object> request;
    private final long now;

    RequestDecider(
            RunRules rules, ExpressionEvaluator evaluator, KnownRuns runs, Map<String, Object> request, long now) {
        this.rules = rules;
        this.evaluator = evaluator;
        this.runs = runs;
        this.request = request;
        this.now = now;
    }

    Decision decide(StageMatches matches, boolean sendsCookie) {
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
        return decide(stages, sendsCookie ? runs.ofBrowser().orElse(null) : null);
    }

    // The run is null when the request has no cookie, and the one of the cookie can be over.
    private Decision decide(List<StageNode> stages, @Nullable RunState run) {
        List<StageNode> candidates = run == null
                ? List.of()
                : stages.stream().filter(rules::canUseCookie).toList();
        // The SDK sees at once that a run in the cookie has expired, but has to ask Redis for any other.
        boolean isUnreadable = run != null && run.storage() == StoragePolicy.CLIENT && run.isExpired(now);
        if (!candidates.isEmpty() && !isUnreadable) {
            return run.isAlive(now) ? decideWithRun(stages, candidates, run) : decideWithoutRun(stages);
        }
        List<StageNode> searching = stages.stream()
                .filter(stage -> RunRules.searches(stage, run == null))
                .toList();
        return searching.isEmpty() ? decideWithoutRun(stages) : decideWithLookup(stages, searching);
    }

    private Decision decideWithoutRun(List<StageNode> stages) {
        return startNewRun(stages).orElseGet(() -> Decision.blocked(stages.get(0), TrialRule.RUN));
    }

    private Decision decideWithLookup(List<StageNode> stages, List<StageNode> searching) {
        Map<StageNode, LookupValues> searches = new LinkedHashMap<>();
        for (StageNode stage : searching) {
            Optional<LookupValues> values = ExpressionEvaluator.sourceOf(stage, ExpressionKind.LOOKUP_PARAMS) == null
                    ? Optional.empty()
                    : evaluator.evaluateGroups(stage, ExpressionKind.LOOKUP_PARAMS, request);
            if (values.isEmpty()) {
                return Decision.impossible(stage, TrialRule.RESOLUTION);
            }
            searches.put(stage, values.get());
        }
        Map<RunState, LookupValues> possible = new LinkedHashMap<>();
        runs.all()
                .forEach(
                        run -> possible.put(run, RunLookup.valuesOf(run, rules.stage(run.stageKey()), evaluator, now)));
        RunLookup lookup = RunLookup.search(searches, possible);
        RunState found = lookup.found();
        Decision decision =
                found == null ? decideWithoutRun(stages) : decideWithRun(stages, lookup.stagesFor(found), found);
        return decision.after(lookup.describe(runs));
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
            return new Decision(stage, run, problem.get(), false, null, null);
        }
        if (stage.validatorOrDefault().requestValidator() == null) {
            return new Decision(stage, run, null, false, null, null);
        }
        Map<String, Object> variables = new HashMap<>(request);
        variables.put(CelVariables.CONTEXT, run == null ? Map.of() : run.context());
        Evaluation evaluation = evaluator
                .evaluate(stage, ExpressionKind.REQUEST_VALIDATOR, variables)
                .map(result -> evaluator.explain(stage, ExpressionKind.REQUEST_VALIDATOR, variables, result))
                .orElse(null);
        boolean passes = evaluation != null && evaluation.is(EvaluationResult.TRUE);
        return new Decision(stage, run, passes ? null : TrialRule.REQUEST_CHECK, evaluation == null, evaluation, null);
    }
}
