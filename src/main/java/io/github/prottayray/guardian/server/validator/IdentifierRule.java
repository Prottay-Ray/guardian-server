package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.model.StageNode;

final class IdentifierRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        for (StageNode stage : context.stages()) {
            if (stage.identifier() == null) {
                issues.error(IssueCode.REQUIRED, stage, StageFields.IDENTIFIER, "A stage identifier is required");
            } else {
                checkInitialization(stage, context.topology().isStart(stage.stageKey()), issues);
                checkLookupPresence(stage, issues);
            }
        }
    }

    private static void checkInitialization(StageNode stage, boolean isStart, IssueCollector issues) {
        boolean initializes = stage.identifier().resolutionPolicy() == ResolutionPolicy.INITIALIZE;
        if (initializes != isStart) {
            issues.error(
                    IssueCode.INVALID_RESOLUTION,
                    stage,
                    StageFields.RESOLUTION_POLICY,
                    initializes ? "Only the start stage can use INITIALIZE" : "The start stage must use INITIALIZE");
        }
    }

    private static void checkLookupPresence(StageNode stage, IssueCollector issues) {
        ResolutionPolicy policy = stage.identifier().resolutionPolicy();
        if (policy.usesLookup() && stage.identifier().lookupParams() == null) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.LOOKUP_PARAMS, policy + " requires lookup parameters");
        }
    }
}
