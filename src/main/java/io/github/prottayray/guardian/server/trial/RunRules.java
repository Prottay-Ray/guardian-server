package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.FlowTopology;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

final class RunRules {

    private final Map<UUID, StageNode> stages;
    private final FlowTopology topology;

    RunRules(FlowGraph graph) {
        stages = graph.stages().stream()
                .collect(Collectors.toMap(
                        StageNode::stageKey, Function.identity(), (first, second) -> first, LinkedHashMap::new));
        topology = new FlowTopology(graph);
    }

    static @Nullable ResolutionPolicy policyOf(StageNode stage) {
        return stage.identifier() == null ? null : stage.identifier().resolutionPolicy();
    }

    static boolean startsRun(StageNode stage) {
        return policyOf(stage) == ResolutionPolicy.INITIALIZE;
    }

    // COOKIE_OR_IDENTIFIER does not search when the browser sent a cookie, whatever is in it.
    static boolean searches(StageNode stage, boolean isCookieMissing) {
        ResolutionPolicy policy = policyOf(stage);
        return policy == ResolutionPolicy.IDENTIFIER_ONLY
                || isCookieMissing && policy == ResolutionPolicy.COOKIE_OR_IDENTIFIER;
    }

    @Nullable StageNode stage(UUID stageKey) {
        return stages.get(stageKey);
    }

    // A first stage only continues a run when a connector leads to it.
    boolean canUseCookie(StageNode stage) {
        ResolutionPolicy policy = policyOf(stage);
        return policy == ResolutionPolicy.COOKIE_ONLY
                || policy == ResolutionPolicy.COOKIE_OR_IDENTIFIER
                || startsRun(stage)
                        && !topology.predecessorsOf(stage.stageKey()).isEmpty();
    }

    boolean canFollow(RunState run, StageNode next) {
        return topology.successorsOf(run.stageKey()).contains(next.stageKey());
    }

    Optional<TrialRule> findProblem(RunState run, StageNode next, long now) {
        if (!canFollow(run, next)) {
            return Optional.of(TrialRule.ORDER);
        }
        return isRepeatedWrongly(run, next) ? Optional.of(TrialRule.REPETITION) : findTimingProblem(run, next, now);
    }

    private boolean isRepeatedWrongly(RunState run, StageNode next) {
        if (run.stageKey().equals(next.stageKey())) {
            Integer maximum = next.validatorOrDefault().repeatMax();
            return maximum != null && run.stageCount() >= maximum;
        }
        return run.stageCount()
                < Lookup.require(stages, run.stageKey()).validatorOrDefault().repeatMin();
    }

    private static Optional<TrialRule> findTimingProblem(RunState run, StageNode next, long now) {
        ValidatorSpec validator = next.validatorOrDefault();
        long passed = now - run.doneAt();
        // The clocks of instances differ. A run in Redis only knows the one of Redis.
        long tolerance = run.isInCookie() ? Limits.CLOCK_TOLERANCE_MS : 0;
        if (passed + tolerance < validator.delayMinMs()) {
            return Optional.of(TrialRule.TOO_EARLY);
        }
        Long maximum = validator.delayMaxMs();
        return maximum != null && passed - tolerance > maximum ? Optional.of(TrialRule.TOO_LATE) : Optional.empty();
    }
}
