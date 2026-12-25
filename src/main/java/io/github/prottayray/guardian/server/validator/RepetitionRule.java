package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;

final class RepetitionRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        for (StageNode stage : context.stages()) {
            boolean repeats = stage.validatorOrDefault().allowsRepetition();
            boolean hasSelfConnector = context.topology().hasSelfConnector(stage.stageKey());
            if (repeats && !hasSelfConnector) {
                report(
                        stage,
                        "The stage can happen more than once, but has no connector to itself. Set repeatMin and repeatMax "
                                + "to 1, or connect the stage to itself",
                        issues);
            } else if (!repeats && hasSelfConnector) {
                report(
                        stage,
                        "The stage has a connector to itself, but can happen only once. Set repeatMax to 2 or more, or to "
                                + "null for any number of times, or remove the connector",
                        issues);
            }
        }
    }

    private static void report(StageNode stage, String message, IssueCollector issues) {
        issues.error(IssueCode.INVALID_REPETITION, stage, StageFields.REPEAT_MAX, message);
    }
}
