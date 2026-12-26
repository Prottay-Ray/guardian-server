package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "A project that uses a service. Everybody who sees the service sees the names of all of them")
public record ServiceProjectResponse(
        long id,
        String name,

        @Schema(description = "False when only versions from before still use the service")
        boolean assigned,

        @Schema(description = "Whether the caller can open the project")
        boolean visible,

        @Schema(
                description =
                        "All flows that check requests of the service now, also those that the caller cannot open")
        List<ServiceFlowResponse> flows) {}
