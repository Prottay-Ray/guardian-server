package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenCheckResponse(
        boolean usable,

        @Schema(description = "Whether the link came by email together with a one-time code")
        boolean codeRequired) {}
