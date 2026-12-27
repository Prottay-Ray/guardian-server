package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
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
                context.predecessorsOf(stage).stream()
                        .filter(source -> source.storagePolicy() == StoragePolicy.CLIENT)
                        .forEach(source -> warnAboutMinimumWithoutEffect(stage, source, issues));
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
                    "Time limits count from the previous stage, so the first stage cannot have any. Remove the "
                            + "earliest and the latest time");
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
                    "The latest time is at most 30 days, because a run ends 30 days after it started");
        }
    }

    // With server-side storage, only one clock counts, so there every time is exact.
    private static void warnAboutMinimumWithoutEffect(StageNode stage, StageNode source, IssueCollector issues) {
        long minimum = stage.validatorOrDefault().delayMinMs();
        if (minimum > 0 && minimum <= Limits.CLOCK_TOLERANCE_MS) {
            issues.warn(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MIN_MS,
                    "The earliest time has no effect after \"" + source.name() + "\". With client-side storage there, "
                            + "a request can come up to 5 seconds too early, because the clocks of your instances can "
                            + "differ. Use server-side storage there, or an earliest time of more than 5 seconds");
        }
    }

    private static void compareWithTtl(StageNode stage, StageNode source, IssueCollector issues) {
        ValidatorSpec validator = stage.validatorOrDefault();
        if (validator.delayMinMs() >= source.ttlMs()) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MIN_MS,
                    "\"" + source.name() + "\" does not keep the run until the earliest time of this stage, so no "
                            + "request can ever come in time. Lower the earliest time, or keep the run longer there");
        } else if (validator.delayMaxMs() != null && validator.delayMaxMs() > source.ttlMs()) {
            issues.warn(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MAX_MS,
                    "\"" + source.name() + "\" does not keep the run until the latest time of this stage, so a "
                            + "request after that finds no run. Lower the latest time, or keep the run longer there");
        }
    }
}
