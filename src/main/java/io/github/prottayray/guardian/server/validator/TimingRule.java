package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;

final class TimingRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        for (StageNode stage : context.stages()) {
            if (context.topology().isStart(stage.stageKey())) {
                requireNoDelay(stage, issues);
            } else {
                context.predecessorsOf(stage).stream()
                        .filter(source -> source.ttlMs() != null)
                        .forEach(source -> compareWithTtl(stage, source, issues));
            }
        }
    }

    private static void requireNoDelay(StageNode stage, IssueCollector issues) {
        ValidatorSpec validator = stage.validatorOrDefault();
        if (validator.delayMinMs() > 0 || validator.delayMaxMs() != null) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MIN_MS,
                    "The start stage has no preceding stage to delay from");
        }
    }

    private static void compareWithTtl(StageNode stage, StageNode source, IssueCollector issues) {
        ValidatorSpec validator = stage.validatorOrDefault();
        if (validator.delayMinMs() >= source.ttlMs()) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MIN_MS,
                    "Runs expire after \"" + source.name() + "\" before the minimum delay has passed");
        } else if (validator.delayMaxMs() != null && validator.delayMaxMs() > source.ttlMs()) {
            issues.warn(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MAX_MS,
                    "The TTL of \"" + source.name() + "\" ends before the maximum delay");
        }
    }
}
