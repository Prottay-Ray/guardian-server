package io.github.prottayray.guardian.server.responsedto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

// "before" is null for a new setting and "after" for a removed one.
public record PublicationResponse(
        long id,
        long environmentId,
        long settingId,
        @Nullable PublicationStateResponse before,
        @Nullable PublicationStateResponse after,
        @Nullable String comment,
        long publishedBy,
        String publishedByName,
        Instant publishedAt) {}
