package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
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

        @Schema(description = "The agent that did it for the person. Null when the person did it") @Nullable AgentResponse publishedByAgent,

        Instant publishedAt) {}
