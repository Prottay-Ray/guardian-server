package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import java.time.Instant;

public record FlowResponse(
        long id,
        String name,
        String description,
        EntityStatus status,
        Long publishedVersionId,
        Long publishedBy,
        Instant publishedAt,
        Instant createdAt,
        Instant modifiedAt) {}
