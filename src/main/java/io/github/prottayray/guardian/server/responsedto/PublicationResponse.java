package io.github.prottayray.guardian.server.responsedto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record PublicationResponse(
        long id,
        long flowVersionId,
        @Nullable Long previousVersionId,
        long publishedBy,
        String publishedByName,
        Instant publishedAt) {}
