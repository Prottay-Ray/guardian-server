package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

// The access level is the caller's own.
public record ProjectResponse(
        long id,
        String name,
        @Nullable String description,
        AccessLevel accessLevel,
        long flowCount,
        long serviceCount,

        @Schema(description = "People who were added to the project itself")
        long memberCount,

        @Schema(description = "The last change to the project, to one of its flows or versions, or to a setting")
        Instant lastActivityAt,

        Instant createdAt,
        Instant modifiedAt) {}
