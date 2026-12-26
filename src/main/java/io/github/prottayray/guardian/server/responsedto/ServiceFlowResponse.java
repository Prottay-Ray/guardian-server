package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(
        description =
                "A flow that checks requests of a service. Everybody who sees the service sees it, because it can "
                        + "block these requests. What the flow consists of is only for those who can open it")
public record ServiceFlowResponse(
        long id,
        String name,

        @Schema(description = "Whether the caller can open the flow")
        boolean visible,

        @Schema(description = "Where it is on and the service is part of it")
        List<ServiceFlowSettingResponse> settings,

        @Schema(
                description = "Names of up to three Managers of the project, to ask about the flow. Empty when the "
                        + "caller can open the flow, or when the project has none. Then an administrator can help")
        List<String> managers) {}
