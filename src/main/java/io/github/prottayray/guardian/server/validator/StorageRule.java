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
                    "The run ends at this stage, so nothing is kept for a next one. Remove how long to keep it, the "
                            + "context to keep and client-side storage. Server-side storage can stay, and makes the stage count exactly once. Or "
                            + "connect the stage to a next one");
        }
    }

    private static void requireStorage(StageNode stage, IssueCollector issues) {
        if (stage.storagePolicy() == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.STORAGE_POLICY,
                    "Another stage follows, so the run has to be kept until then. Choose client-side storage, "
                            + "where the client of the user keeps the run, or server-side storage, where a store of "
                            + "your services keeps it");
        }
        if (stage.ttlMs() == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.TTL_MS,
                    "Another stage follows, so the run has to be kept until then. Set how long to keep it, which is "
                            + "the time that a user has for the next stage");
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
                    "With client-side storage, a run is kept for at most 24 hours. Shorten the time, or use "
                            + "server-side storage");
        }
    }

    // Otherwise neither the runs nor the versions they started with would ever be done.
    private static void requireTtlWithinRun(StageNode stage, IssueCollector issues) {
        if (stage.ttlMs() != null && stage.ttlMs() > Limits.RUN_MS) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.TTL_MS,
                    "A run is kept for at most 30 days, because it ends 30 days after it started. "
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
                    isEnd
                            ? "The run ends at this stage, so nobody can look it up later. Remove the values that make it "
                                    + "findable"
                            : "Later stages can only look up a run in server-side storage. Use it, or remove the values "
                                    + "that make the run findable");
        }
    }
}
