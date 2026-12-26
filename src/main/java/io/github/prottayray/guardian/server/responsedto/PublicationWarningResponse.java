package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record PublicationWarningResponse(
        @Schema(description = "SERVER_STORAGE_MISSING is the only one so far", example = "SERVER_STORAGE_MISSING")
        String code,

        String message,
        long serviceId,
        String serviceName,

        @Schema(description = "How many connected instances of the service it is about")
        int instances) {}
