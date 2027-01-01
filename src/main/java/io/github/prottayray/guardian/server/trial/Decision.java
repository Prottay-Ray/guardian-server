package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.TriedLookup;
import org.jspecify.annotations.Nullable;

/*
 * What Guardian says before the application gets a request. Without a stage or a problem, the request is no stage.
 * When a setting of the stage is missing or has a mistake, the rule names it.
 */
record Decision(
        @Nullable StageNode stage,
        @Nullable RunState before,
        @Nullable TrialRule rule,
        boolean cannotBeTried,
        @Nullable Evaluation requestCheck,
        // Null when Guardian did not search.
        @Nullable TriedLookup lookup) {

    static final Decision NO_STAGE = new Decision(null, null, null, false, null, null);

    static Decision blocked(@Nullable StageNode stage, TrialRule rule) {
        return new Decision(stage, null, rule, false, null, null);
    }

    static Decision impossible(StageNode stage, TrialRule rule) {
        return new Decision(stage, null, rule, true, null, null);
    }

    Decision after(TriedLookup usedLookup) {
        return new Decision(stage, before, rule, cannotBeTried, requestCheck, usedLookup);
    }

    // Null when the application does not get the request, or gets it although it is no stage.
    @Nullable StageNode allowedStage() {
        return rule == null ? stage : null;
    }

    boolean isAllowed() {
        return allowedStage() != null;
    }

    // Whether the lookup found the run, and not the cookie. A new run has none before.
    boolean isLookedUp() {
        return lookup != null && before != null;
    }
}
