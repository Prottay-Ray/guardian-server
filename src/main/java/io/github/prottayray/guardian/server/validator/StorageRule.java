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
            boolean isEnd = context.topology().isEnd(stage.stageKey());
            if (isEnd) {
                requireNothingKept(stage, issues);
            } else {
                requireStorage(stage, issues);
                requireServerStorageAfterLookup(stage, issues);
            }
            requireServerStorageForIndex(stage, isEnd, issues);
            requireServerStorageForLongWait(stage, issues);
            requireTtlWithinRun(stage, issues);
        }
    }

    // SERVER only leaves a marker there, so that the stage counts exactly once.
    private static void requireNothingKept(StageNode stage, IssueCollector issues) {
        if (stage.storagePolicy() == StoragePolicy.CLIENT
                || stage.ttlMs() != null
                || stage.contextWhitelist() != null) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "The run ends at this stage, so nothing is kept. Remove the TTL and whitelist, and the storage "
                            + "policy unless it is SERVER, which makes the stage count exactly once. Or connect the "
                            + "stage to a next one");
        }
    }

    private static void requireStorage(StageNode stage, IssueCollector issues) {
        if (stage.storagePolicy() == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "A storage policy is required, because another stage follows. Use CLIENT to keep the run in "
                            + "a cookie, or SERVER to keep it in Redis");
        }
        if (stage.ttlMs() == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.TTL_MS,
                    "A TTL is required, because another stage follows. Set ttlMs to the time that the next stage "
                            + "can take, in milliseconds");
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

    private static void requireServerStorageForIndex(StageNode stage, boolean isEnd, IssueCollector issues) {
        boolean isIndexed = stage.identifier() != null && stage.identifier().indexParams() != null;
        if (isIndexed && (isEnd || !stage.keepsRunOnServer())) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.INDEX_PARAMS,
                    "Index parameters require SERVER storage. "
                            + (isEnd ? "The run ends at this stage, so remove them" : "Use it, or remove them"));
        }
    }

    // Otherwise whoever sends the request would receive the run of the user. The SDK does not use such a version.
    private static void requireServerStorageAfterLookup(StageNode stage, IssueCollector issues) {
        boolean usesLookup = stage.identifier() != null
                && stage.identifier().resolutionPolicy().usesLookup();
        if (usesLookup && stage.storagePolicy() == StoragePolicy.CLIENT) {
            issues.error(
                    IssueCode.COOKIE_AFTER_LOOKUP,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "The stage can find its run with a lookup, so CLIENT storage would give the run to whoever sends "
                            + "the request. Use SERVER, or COOKIE_ONLY to find the run");
        }
    }
}
