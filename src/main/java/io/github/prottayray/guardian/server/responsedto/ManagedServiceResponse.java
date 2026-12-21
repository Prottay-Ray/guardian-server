package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import java.time.Instant;

public record ManagedServiceResponse(
        long id,
        String name,
        String description,
        EntityStatus status,
        long credentialRotationGracePeriodMs,
        Instant createdAt,
        Instant modifiedAt) {}
