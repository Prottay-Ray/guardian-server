package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AuthOptionsResponse(
        @Schema(description = "Whether the server sends password links by email")
        boolean emailEnabled) {}
