package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;

final class ServiceStatusRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        context.stages().stream()
                .filter(stage -> !context.services().isActive(stage.requiredServiceId()))
                .forEach(stage -> issues.error(
                        IssueCode.INACTIVE_SERVICE,
                        stage,
                        StageFields.SERVICE_ID,
                        "The service is inactive. Activate it, or choose another one"));
    }

    // A service can become inactive at any time.
    @Override
    public boolean countsForFinalizedVersions() {
        return true;
    }
}
