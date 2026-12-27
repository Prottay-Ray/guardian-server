package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.OtherFlow;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.responsedto.OtherFlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import org.jspecify.annotations.Nullable;

public final class PublicationWarningMapper {

    private static final String REQUEST_IN_OTHER_FLOW = "REQUEST_IN_OTHER_FLOW";

    private PublicationWarningMapper() {}

    public static PublicationWarningResponse aboutInstances(
            String code, String message, long serviceId, String serviceName, int instances) {
        return new PublicationWarningResponse(code, message, serviceId, serviceName, instances, null, null, null);
    }

    // Without another flow, the caller only learns that there is one.
    public static PublicationWarningResponse aboutRequest(
            StageNode stage, String serviceName, @Nullable OtherFlowResponse other) {
        String subject = other == null
                ? "Another flow"
                : "The flow \"" + other.name() + "\" of the project \"" + other.projectName() + "\"";
        return new PublicationWarningResponse(
                REQUEST_IN_OTHER_FLOW,
                subject + " already checks the request of \"" + stage.name() + "\". Each flow checks the request for "
                        + "itself, so an enforced flow blocks users who have no run of it, also when they have one of "
                        + "the other flow",
                stage.serviceId(),
                serviceName,
                0,
                stage.stageKey(),
                stage.name(),
                other);
    }

    public static OtherFlowResponse toResponse(OtherFlow flow, EnforcementMode mode) {
        return new OtherFlowResponse(
                flow.id(), flow.name(), flow.projectId(), flow.projectName(), mode, flow.visible(), flow.managers());
    }
}
