package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.FlowFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import java.util.List;
import java.util.UUID;

final class StructureRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        checkStart(context, issues);
        checkEnds(context, issues);
    }

    private static void checkStart(FlowValidationContext context, IssueCollector issues) {
        List<UUID> starts = context.topology().starts();
        if (starts.size() == 1) {
            List<UUID> unreachable = context.topology().unreachableFrom(starts);
            report(context, unreachable, IssueCode.UNREACHABLE, "The start stage cannot reach this stage", issues);
        } else {
            issues.flowError(
                    IssueCode.START_COUNT,
                    FlowFields.CONNECTORS,
                    "Exactly one start stage is required, found " + starts.size());
        }
    }

    private static void checkEnds(FlowValidationContext context, IssueCollector issues) {
        List<UUID> ends = context.topology().ends();
        if (ends.isEmpty()) {
            issues.flowError(IssueCode.NO_END, FlowFields.CONNECTORS, "At least one end stage is required");
        } else {
            List<UUID> stranded = context.topology().unableToReach(ends);
            report(context, stranded, IssueCode.NO_PATH_TO_END, "This stage cannot reach an end stage", issues);
        }
    }

    private static void report(
            FlowValidationContext context, List<UUID> keys, IssueCode code, String message, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> keys.contains(stage.stageKey()))
                .forEach(stage -> issues.error(code, stage, FlowFields.CONNECTORS, message));
    }
}
