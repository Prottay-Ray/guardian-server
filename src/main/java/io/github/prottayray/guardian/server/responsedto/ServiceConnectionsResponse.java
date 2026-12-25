package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record ServiceConnectionsResponse(
        @Schema(description = "Where services reach this server. Null when the deployment does not say it") @Nullable String serverUrl,

        @Schema(description = "One entry for each environment")
        List<ServiceConnectionResponse> items) {}
