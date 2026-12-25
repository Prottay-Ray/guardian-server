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
                    warnAboutLookup(stage, issues);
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
                    "With CLIENT storage, a browser can repeat the stage more often by sending an older cookie again. "
                            + "Use SERVER to count exactly");
        }
    }

    // When no branch uses Redis, nothing could tell that another one was taken, and the author chose that.
    private static void warnAboutInexactBranch(StageNode stage, FlowValidationContext context, IssueCollector issues) {
        List<StageNode> branches = context.successorsOf(stage).stream()
                .filter(next -> !next.stageKey().equals(stage.stageKey()))
                .toList();
        if (branches.size() > 1 && branches.stream().anyMatch(StageNode::keepsRunOnServer)) {
            issues.warn(
                    IssueCode.INEXACT_BRANCH,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "With CLIENT storage, a browser can take several of the next stages by sending an older cookie "
                            + "again. Use SERVER when only one of them may be taken");
        }
    }

    private static void warnAboutLookup(StageNode stage, IssueCollector issues) {
        if (stage.identifier() != null && stage.identifier().lookupParams() != null) {
            issues.warn(
                    IssueCode.COOKIE_AFTER_LOOKUP,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "With CLIENT storage, whoever sends this request receives the run in a cookie. Use SERVER when "
                            + "that is not the browser of the user, for example a webhook");
        }
    }
}
