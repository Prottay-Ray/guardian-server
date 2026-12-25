package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record AllowedNetworkListResponse(
        @Schema(description = "Changes whenever the list changes")
        String revision,

        @Schema(description = "Empty when all networks are allowed")
        List<AllowedNetworkResponse> networks) {}
