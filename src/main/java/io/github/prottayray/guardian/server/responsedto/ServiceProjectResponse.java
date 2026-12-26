package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.FlowReference;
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

        @Schema(description = "The flows that check requests of the service now, as far as the caller can see them")
        List<FlowReference> flows,

        @Schema(description = "Whether there are more such flows, which the caller cannot see")
        boolean hasHiddenFlows) {}
