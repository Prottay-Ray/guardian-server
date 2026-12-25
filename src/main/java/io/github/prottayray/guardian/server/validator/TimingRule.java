package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.Limits;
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
                requireDelayWithinRun(stage, issues);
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
                    "The start stage has no stage before it, so it cannot have a delay. Set delayMinMs to 0 and "
                            + "delayMaxMs to null");
        }
    }

    // The minimum needs no such check, because it has to be shorter than the TTL of the stage before.
    private static void requireDelayWithinRun(StageNode stage, IssueCollector issues) {
        Long maximum = stage.validatorOrDefault().delayMaxMs();
        if (maximum != null && maximum > Limits.RUN_MS) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MAX_MS,
                    "The maximum delay is at most 30 days, because a run ends 30 days after it started");
        }
    }

    private static void compareWithTtl(StageNode stage, StageNode source, IssueCollector issues) {
        ValidatorSpec validator = stage.validatorOrDefault();
        if (validator.delayMinMs() >= source.ttlMs()) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MIN_MS,
                    "The run expires after \"" + source.name() + "\" before the minimum delay has passed. Lower the "
                            + "delay, or raise the TTL of that stage");
        } else if (validator.delayMaxMs() != null && validator.delayMaxMs() > source.ttlMs()) {
            issues.warn(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MAX_MS,
                    "The TTL of \"" + source.name()
                            + "\" ends before the maximum delay, so a later request finds no run. Lower "
                            + "the delay, or raise the TTL");
        }
    }
}
