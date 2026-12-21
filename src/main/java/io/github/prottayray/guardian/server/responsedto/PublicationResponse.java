package io.github.prottayray.guardian.server.responsedto;

import java.time.Instant;

public record PublicationResponse(
        long id, long flowVersionId, Long previousVersionId, long publishedBy, Instant publishedAt) {}
