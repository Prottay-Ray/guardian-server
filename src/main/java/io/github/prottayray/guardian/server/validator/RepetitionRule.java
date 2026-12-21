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
                report(stage, "Repeating a stage requires a connector to itself", issues);
            } else if (!repeats && hasSelfConnector) {
                report(stage, "A stage connected to itself must allow more than one repetition", issues);
            }
        }
    }

    private static void report(StageNode stage, String message, IssueCollector issues) {
        issues.error(IssueCode.INVALID_REPETITION, stage, StageFields.REPEAT_MAX, message);
    }
}
