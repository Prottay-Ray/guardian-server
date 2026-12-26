package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record StageConfigurationResponse(
        @Schema(description = "Identifies the stage in its version. Another version can have the same key")
        UUID stageKey,

        String serviceName,
        String name,
        @Nullable StoragePolicy storagePolicy,
        @Nullable Long ttlMs,
        @Nullable List<String> contextWhitelist,

        @Schema(description = "Without requestMatcher and lookupParams for a stage of another service")
        IdentifierSpec identifier,

        @Schema(description = "Without requestValidator and responseValidator for a stage of another service")
        ValidatorSpec validator) {}
