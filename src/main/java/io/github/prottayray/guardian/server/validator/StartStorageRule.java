package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;

// Every request to the first stage starts a new run, so with server-side storage each of them takes space there.
final class StartStorageRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> context.topology().isStart(stage.stageKey()))
                .filter(StageNode::keepsRunOnServer)
                .forEach(stage -> issues.warn(
                        IssueCode.SERVER_STORAGE_AT_START,
                        stage,
                        StageFields.STORAGE_POLICY,
                        "With server-side storage on the first stage, everyone who can send this request writes to the "
                                + "store of your services, and many requests can fill it. Use client-side storage for "
                                + "the stages before a user is known, and server-side storage from the first critical "
                                + "one on, also when that is the last one. If only known users or services can send "
                                + "this request, you can keep it"));
    }
}
