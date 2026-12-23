package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.ContextStoragePolicy;
import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record StageConfigurationResponse(
        long id,
        UUID stageKey,
        long serviceId,
        String serviceName,
        String name,
        StageType type,
        @Nullable ContextStoragePolicy contextStoragePolicy,
        @Nullable Long ttlMs,
        @Nullable List<String> contextWhitelist,
        IdentifierSpec identifier,
        ValidatorSpec validator) {}
