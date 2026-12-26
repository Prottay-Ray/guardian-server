package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;

// Every request to the first stage starts a new run, so with SERVER storage each of them takes space in Redis.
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
                        "With SERVER storage on the first stage, everyone who can send this request writes to Redis, "
                                + "and many requests can fill it. Use CLIENT for the stages before a user is known, "
                                + "and SERVER from the first critical one on, also when that is the last one. If only known users or services can send "
                                + "this request, you can keep it"));
    }
}
