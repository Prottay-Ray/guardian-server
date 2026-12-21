package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.FlowFields;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.FlowGraph;

final class EnabledModeRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        FlowGraph graph = context.graph();
        if (!graph.contextPropagationEnabled() && graph.enforcementMode() == EnforcementMode.DISABLED) {
            issues.flowError(
                    IssueCode.NOTHING_ENABLED,
                    FlowFields.ENFORCEMENT_MODE,
                    "Enable context propagation, enforcement or both");
        }
    }
}
