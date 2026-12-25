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
            requireTtlWithinRun(stage, issues);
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
        boolean isLong =
                stage.ttlMs() != null && stage.ttlMs() > Limits.CLIENT_STORAGE_TTL_MS && stage.ttlMs() <= Limits.RUN_MS;
        if (isLong && stage.storagePolicy() == StoragePolicy.CLIENT) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.TTL_MS,
                    "With CLIENT storage, the TTL is at most 24 hours. Use SERVER for longer waits");
        }
    }

    // Otherwise neither the runs nor the versions they started with would ever be done.
    private static void requireTtlWithinRun(StageNode stage, IssueCollector issues) {
        if (stage.ttlMs() != null && stage.ttlMs() > Limits.RUN_MS) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.TTL_MS,
                    "The TTL is at most 30 days, because a run ends 30 days after it started. "
                            + "Keep what has to be remembered for longer in the database of your application");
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
