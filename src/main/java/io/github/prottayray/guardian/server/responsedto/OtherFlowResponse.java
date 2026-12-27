package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(
        description = "Another flow that already checks a request. Everybody who sees the service sees it, but "
                + "an agent only when its token covers the flow")
public record OtherFlowResponse(
        long id,
        String name,
        long projectId,
        String projectName,

        @Schema(description = "MONITOR or ENFORCE. The stricter one when several settings are for these audiences")
        EnforcementMode enforcementMode,

        @Schema(description = "Whether the caller can open the flow")
        boolean visible,

        @Schema(
                description = "Names of up to three Managers of the project, to ask about the flow. Empty when the "
                        + "caller can open the flow, or when the project has none. Then an administrator can help")
        List<String> managers) {}
