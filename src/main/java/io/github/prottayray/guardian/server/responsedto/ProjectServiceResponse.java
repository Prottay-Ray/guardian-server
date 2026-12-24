package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ProjectServiceResponse(
        long serviceId,
        String name,
        @Nullable String description,
        EntityStatus status,
        @Nullable Long assignedBy,
        @Nullable String assignedByName,
        Instant assignedAt) {}
