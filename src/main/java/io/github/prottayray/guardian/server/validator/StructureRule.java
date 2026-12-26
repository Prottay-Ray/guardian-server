package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.FlowFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

final class StructureRule implements FlowRule {

    private static final String UNREACHABLE =
            "The first stage cannot reach this stage. Connect an earlier stage to it, or remove it";
    private static final String NO_PATH =
            "This stage cannot reach a last stage. Connect it to a next stage that leads to one";

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        checkStart(context, issues);
        checkEnds(context, issues);
    }

    private static void checkStart(FlowValidationContext context, IssueCollector issues) {
        List<UUID> starts = context.topology().starts();
        if (starts.size() == 1) {
            List<UUID> unreachable = context.topology().unreachableFrom(starts);
            report(context, unreachable, IssueCode.UNREACHABLE, UNREACHABLE, issues);
        } else {
            issues.flowError(
                    IssueCode.START_COUNT,
                    FlowFields.CONNECTORS,
                    "Exactly one first stage is required, and this flow has " + starts.size() + namesOf(context, starts)
                            + ". The first stage has a connector to a next stage, and none leads to it, not even its own");
        }
    }

    private static void checkEnds(FlowValidationContext context, IssueCollector issues) {
        List<UUID> ends = context.topology().ends();
        if (ends.isEmpty()) {
            issues.flowError(
                    IssueCode.NO_END,
                    FlowFields.CONNECTORS,
                    "At least one last stage is required. A last stage has a connector from an earlier stage, and none "
                            + "leads away from it, not even its own");
        } else {
            List<UUID> stranded = context.topology().unableToReach(ends);
            report(context, stranded, IssueCode.NO_PATH_TO_END, NO_PATH, issues);
        }
    }

    private static String namesOf(FlowValidationContext context, List<UUID> keys) {
        return keys.isEmpty()
                ? ""
                : context.stages().stream()
                        .filter(stage -> keys.contains(stage.stageKey()))
                        .map(stage -> '"' + stage.name() + '"')
                        .collect(Collectors.joining(", ", ": ", ""));
    }

    private static void report(
            FlowValidationContext context, List<UUID> keys, IssueCode code, String message, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> keys.contains(stage.stageKey()))
                .forEach(stage -> issues.error(code, stage, FlowFields.CONNECTORS, message));
    }
}
