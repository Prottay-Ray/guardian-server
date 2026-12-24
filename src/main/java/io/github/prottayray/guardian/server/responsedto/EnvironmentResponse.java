package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.EnvironmentType;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record EnvironmentResponse(
        long id,
        String name,
        @Nullable String description,
        EnvironmentType type,
        EntityStatus status,
        Instant createdAt,
        Instant modifiedAt) {}
