package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record PublicationCheckResponse(
        @Schema(description = "What would not work after publishing. None of them stops it")
        List<PublicationWarningResponse> warnings) {}
