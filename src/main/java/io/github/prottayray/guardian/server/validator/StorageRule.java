package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.StageNode;

final class StorageRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        for (StageNode stage : context.stages()) {
            if (context.topology().isEnd(stage.stageKey())) {
                requireNoStorage(stage, issues);
            } else {
                requireStorage(stage, issues);
            }
            requireServerStorageForIndex(stage, issues);
            requireServerStorageForLongWait(stage, issues);
            warnAboutInexactRepetition(stage, issues);
        }
    }

    private static void requireNoStorage(StageNode stage, IssueCollector issues) {
        if (stage.storagePolicy() != null || stage.ttlMs() != null || stage.contextWhitelist() != null) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "An end stage cannot have a storage policy, TTL or whitelist");
        }
    }

    private static void requireStorage(StageNode stage, IssueCollector issues) {
        if (stage.storagePolicy() == null) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.STORAGE_POLICY, "A storage policy is required");
        }
        if (stage.ttlMs() == null) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.TTL_MS, "A TTL is required");
        }
    }

    // An old or stolen cookie needs a certain end.
    private static void requireServerStorageForLongWait(StageNode stage, IssueCollector issues) {
        boolean isLong = stage.ttlMs() != null && stage.ttlMs() > Limits.CLIENT_STORAGE_TTL_MS;
        if (isLong && stage.storagePolicy() == StoragePolicy.CLIENT) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.TTL_MS,
                    "With CLIENT storage, the TTL is at most 24 hours. Use SERVER for longer waits");
        }
    }

    /*
     * A browser can send an older cookie again, so only Redis counts exactly. Every stage has a maximum, which is
     * usually 1. A higher one was chosen on purpose, for example to limit attempts, so only then is a warning useful.
     */
    private static void warnAboutInexactRepetition(StageNode stage, IssueCollector issues) {
        Integer maximum = stage.validatorOrDefault().repeatMax();
        if (stage.storagePolicy() == StoragePolicy.CLIENT && maximum != null && maximum > 1) {
            issues.warn(
                    IssueCode.INEXACT_REPETITION,
                    stage,
                    StageFields.REPEAT_MAX,
                    "With CLIENT storage, a browser can repeat the stage more often by sending an older cookie again. "
                            + "Use SERVER to count exactly");
        }
    }

    private static void requireServerStorageForIndex(StageNode stage, IssueCollector issues) {
        boolean isIndexed = stage.identifier() != null && stage.identifier().indexParams() != null;
        if (isIndexed && !stage.keepsRunOnServer()) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.INDEX_PARAMS,
                    "Index parameters require SERVER storage");
        }
    }
}
