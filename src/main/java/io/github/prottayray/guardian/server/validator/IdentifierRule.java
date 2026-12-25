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
                issues.error(
                        IssueCode.REQUIRED,
                        stage,
                        StageFields.IDENTIFIER,
                        "A stage identifier is required. It says which requests are this stage, and how to find their run");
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
                    initializes
                            ? "Only the start stage can use INITIALIZE. Use COOKIE_ONLY, IDENTIFIER_ONLY or "
                                    + "COOKIE_OR_IDENTIFIER here"
                            : "The start stage must use INITIALIZE, because no run exists before it");
        }
    }

    private static void checkLookupPresence(StageNode stage, IssueCollector issues) {
        ResolutionPolicy policy = stage.identifier().resolutionPolicy();
        if (policy.usesLookup() && stage.identifier().lookupParams() == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.LOOKUP_PARAMS,
                    policy
                            + " requires lookup parameters, such as {\"payment\": [request.body.paymentId]}. Use COOKIE_ONLY to "
                            + "find the run without them");
        }
    }
}
