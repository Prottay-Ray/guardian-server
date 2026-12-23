package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ManagedServiceResponse(
        long id,
        String name,
        @Nullable String description,
        EntityStatus status,
        long credentialRotationGracePeriodMs,
        Instant createdAt,
        Instant modifiedAt) {}
