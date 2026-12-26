package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.enums.BlockedReason;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.TrialOutcome;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.SeenRequest;
import io.github.prottayray.guardian.server.model.SeenResponse;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.TrialStart;
import io.github.prottayray.guardian.server.model.TrialStep;
import io.github.prottayray.guardian.server.model.TriedStep;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/*
 * Plays the requests of a list one after another against a flow, as the SDK would handle them. It changes nothing and
 * keeps nothing, and no value of a request may get into a log.
 */
public final class FlowTrial {

    private static final int FIRST_ERROR_STATUS = 400;

    private final FlowGraph graph;
    private final RunRules rules;
    private final RunProgress progress;
    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();
    private final KnownRuns runs = new KnownRuns();
    private long now;

    private FlowTrial(FlowGraph graph) {
        this.graph = graph;
        this.rules = new RunRules(graph);
        this.progress = new RunProgress(graph);
    }

    public static List<TriedStep> play(FlowGraph graph, @Nullable TrialStart start, List<TrialStep> steps) {
        TrialSize.requireAcceptable(start, steps);
        FlowTrial trial = new FlowTrial(graph);
        if (start != null) {
            trial.startAfter(start);
        }
        List<TriedStep> results = new ArrayList<>();
        for (TrialStep step : steps) {
            results.add(trial.take(step));
        }
        return results;
    }

    private void startAfter(TrialStart start) {
        StageNode stage = progress.stage(start.stageKey())
                .filter(known -> !progress.endsRun(known) && RunProgress.canKeepRun(known))
                .orElseThrow(() -> new ApiException(
                        ErrorCode.INVALID_REQUEST,
                        "No run can continue after this stage. Choose where to keep the run and for how long, and connect "
                                + "a stage that follows"));
        runs.start(progress.moveOn(null, stage, merge(Map.of(), start.context()), now));
    }

    private TriedStep take(TrialStep step) {
        now += step.afterMs();
        boolean isExpired = runs.ofBrowser()
                .filter(run -> !run.hasEnded() && run.isExpired(now))
                .isPresent();
        SeenRequest request = RequestReader.read(step.request());
        Map<String, Object> variables = RequestReader.variableOf(request);
        StageMatches matches = StageMatches.find(graph.stages(), step.serviceId(), evaluator, variables);
        TriedStep.TriedStepBuilder result = TriedStep.builder()
                .runExpired(isExpired && step.sendsCookie())
                .matchers(matches.closest(evaluator, variables))
                .request(request)
                .removedFromContext(List.of());
        if (matches.isForSeveralServices()) {
            result.outcome(TrialOutcome.SEVERAL_SERVICES);
        } else {
            Decision decision = new RequestDecider(rules, evaluator, runs, variables, now)
                    .decide(matches.ofOneService(), step.sendsCookie());
            describe(decision, result);
            if (decision.isAllowed()) {
                answer(decision, step, variables, result);
            }
        }
        return result.runAfter(runs.ofBrowser()
                        .filter(run -> run.isAlive(now))
                        .map(run -> run.at(now))
                        .orElse(null))
                .build();
    }

    private static void describe(Decision decision, TriedStep.TriedStepBuilder result) {
        result.stageKey(decision.stage() == null ? null : decision.stage().stageKey())
                .rule(decision.rule())
                .lookup(decision.lookup())
                .requestCheck(decision.requestCheck());
        if (decision.cannotBeTried()) {
            result.outcome(TrialOutcome.CANNOT_TRY);
        } else if (decision.rule() == null) {
            result.outcome(TrialOutcome.NO_STAGE);
        } else {
            result.outcome(TrialOutcome.BLOCKED)
                    .blockedReason(
                            decision.rule() == TrialRule.RUN || decision.isLookedUp()
                                    ? BlockedReason.FLOW_RUN_NOT_FOUND
                                    : BlockedReason.FLOW_VIOLATION);
        }
    }

    // The application handles the request, and its answer decides whether the stage is done.
    private void answer(
            Decision decision, TrialStep step, Map<String, Object> request, TriedStep.TriedStepBuilder result) {
        StageNode stage = decision.stage();
        SeenResponse response = RequestReader.read(step.response());
        Map<String, Object> before =
                decision.before() == null ? Map.of() : decision.before().context();
        Map<String, Object> context = merge(before, step.stores());
        Map<String, Object> variables = new HashMap<>(request);
        variables.putAll(RequestReader.variableOf(response));
        variables.put(CelVariables.CONTEXT, context);
        result.response(response);

        TrialRule problem = findProblem(stage, response, variables, result);
        if (problem != null) {
            result.rule(problem);
        } else if (progress.endsRun(stage)) {
            runs.moveOn(decision, null, step.sendsCookie());
            result.outcome(TrialOutcome.DONE);
        } else if (canKeepRun(stage)) {
            runs.moveOn(decision, progress.moveOn(decision.before(), stage, context, now), step.sendsCookie());
            result.outcome(TrialOutcome.DONE).removedFromContext(RunProgress.removedFrom(context, stage));
        } else {
            result.outcome(TrialOutcome.CANNOT_TRY).rule(TrialRule.STORAGE);
        }
    }

    // After a lookup, a cookie would give the run to whoever sent the request. The SDK does not use such a version.
    private static boolean canKeepRun(StageNode stage) {
        return RunProgress.canKeepRun(stage) && (stage.keepsRunOnServer() || !RunRules.searches(stage, true));
    }

    private @Nullable TrialRule findProblem(
            StageNode stage, SeenResponse response, Map<String, Object> variables, TriedStep.TriedStepBuilder result) {
        if (stage.validatorOrDefault().responseValidator() == null) {
            result.outcome(TrialOutcome.NOT_DONE);
            return response.statusCode() < FIRST_ERROR_STATUS ? null : TrialRule.RESPONSE_STATUS;
        }
        Evaluation evaluation = evaluator
                .evaluate(stage, ExpressionKind.RESPONSE_VALIDATOR, variables)
                .map(found -> evaluator.explain(stage, ExpressionKind.RESPONSE_VALIDATOR, variables, found))
                .orElse(null);
        result.responseCheck(evaluation).outcome(evaluation == null ? TrialOutcome.CANNOT_TRY : TrialOutcome.NOT_DONE);
        return evaluation != null && evaluation.is(EvaluationResult.TRUE) ? null : TrialRule.RESPONSE_CHECK;
    }

    private Map<String, Object> merge(Map<String, Object> context, Map<String, Object> stores) {
        Map<String, Object> stored = ContextReader.read(stores);
        if (!graph.contextPropagationEnabled()) {
            return Map.of();
        }
        Map<String, Object> merged = new LinkedHashMap<>(context);
        merged.putAll(stored);
        return merged;
    }
}
