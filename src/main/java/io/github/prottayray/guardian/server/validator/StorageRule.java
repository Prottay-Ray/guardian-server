package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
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
        }
    }

    private static void requireNoStorage(StageNode stage, IssueCollector issues) {
        if (stage.contextStoragePolicy() != null || stage.ttlMs() != null || stage.contextWhitelist() != null) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.CONTEXT_STORAGE_POLICY,
                    "An end stage cannot have a storage policy, TTL or whitelist");
        }
    }

    private static void requireStorage(StageNode stage, IssueCollector issues) {
        if (stage.contextStoragePolicy() == null) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.CONTEXT_STORAGE_POLICY, "A storage policy is required");
        }
        if (stage.ttlMs() == null) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.TTL_MS, "A TTL is required");
        }
    }

    private static void requireServerStorageForIndex(StageNode stage, IssueCollector issues) {
        boolean isIndexed = stage.identifier() != null && stage.identifier().indexParams() != null;
        if (isIndexed && !stage.storesContextOnServer()) {
            issues.error(
                    IssueCode.INVALID_STORAGE,
                    stage,
                    StageFields.INDEX_PARAMS,
                    "Index parameters require SERVER storage");
        }
    }
}
