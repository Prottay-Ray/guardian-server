package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.ContextStoragePolicy;
import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.util.List;
import java.util.UUID;

public record StageConfigurationResponse(
        long id,
        UUID stageKey,
        long serviceId,
        String serviceName,
        String name,
        StageType type,
        ContextStoragePolicy contextStoragePolicy,
        Long ttlMs,
        List<String> contextWhitelist,
        IdentifierSpec identifier,
        ValidatorSpec validator) {}
