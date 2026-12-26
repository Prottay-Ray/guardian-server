package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.List;

// Warns where somebody could rely on something that a run cannot guarantee while it is only in a cookie.
final class ClientStorageRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> stage.storagePolicy() == StoragePolicy.CLIENT)
                .forEach(stage -> {
                    warnAboutInexactRepetition(stage, issues);
                    warnAboutInexactBranch(stage, context, issues);
                });
    }

    // Every stage has a maximum, which is usually 1. A higher one was chosen on purpose, for example to limit
    // attempts, so only then is a warning useful.
    private static void warnAboutInexactRepetition(StageNode stage, IssueCollector issues) {
        Integer maximum = stage.validatorOrDefault().repeatMax();
        if (maximum != null && maximum > 1) {
            issues.warn(
                    IssueCode.INEXACT_REPETITION,
                    stage,
                    StageFields.REPEAT_MAX,
                    "With client-side storage, a client can repeat the stage more often by sending an older state "
                            + "again. Use server-side storage to count exactly");
        }
    }

    // The first branch with server-side storage leaves a marker there, which stops every other one that has it too.
    // When no branch has it, nothing could tell that another one was taken, and the author chose that. The way out is
    // at the next stages, because server-side storage at this one could let everybody fill it.
    private static void warnAboutInexactBranch(StageNode stage, FlowValidationContext context, IssueCollector issues) {
        List<StageNode> branches = context.successorsOf(stage).stream()
                .filter(next -> !next.stageKey().equals(stage.stageKey()))
                .toList();
        if (branches.stream().anyMatch(StageNode::keepsRunOnServer)
                && !branches.stream().allMatch(StageNode::keepsRunOnServer)) {
            issues.warn(
                    IssueCode.INEXACT_BRANCH,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "With client-side storage, a client can take several of the next stages by sending an older "
                            + "state again. When only one of them may be taken, use server-side storage on every next "
                            + "stage, also on a last one");
        }
    }
}
