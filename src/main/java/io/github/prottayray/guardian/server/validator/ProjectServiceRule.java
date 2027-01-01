package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;

final class ProjectServiceRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> !context.services().isAssigned(stage.requiredServiceId()))
                .forEach(stage -> issues.error(
                        IssueCode.SERVICE_NOT_IN_PROJECT,
                        stage,
                        StageFields.SERVICE_ID,
                        "The project of the flow may not use this service. Choose another one, or ask an administrator to "
                                + "assign it"));
    }

    // A service can leave the project at any time.
    @Override
    public boolean countsForFinalizedVersions() {
        return true;
    }
}
