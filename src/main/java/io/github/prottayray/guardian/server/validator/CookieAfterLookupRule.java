package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.StageNode;

// Otherwise whoever sends the request would receive the run of the user. The SDK does not use such a version.
final class CookieAfterLookupRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> !context.topology().isEnd(stage.stageKey()))
                .filter(stage -> stage.storagePolicy() == StoragePolicy.CLIENT && usesLookup(stage))
                .forEach(stage -> issues.error(
                        IssueCode.COOKIE_AFTER_LOOKUP,
                        stage,
                        StageFields.STORAGE_POLICY,
                        "The stage can find its run with a lookup, so client-side storage would give the run to "
                                + "whoever sends the request. Use server-side storage, or a run that is sent by the "
                                + "client"));
    }

    // It would give away runs of users.
    @Override
    public boolean countsForFinalizedVersions() {
        return true;
    }

    private static boolean usesLookup(StageNode stage) {
        return stage.identifier() != null
                && stage.identifier().requiredResolution().usesLookup();
    }
}
