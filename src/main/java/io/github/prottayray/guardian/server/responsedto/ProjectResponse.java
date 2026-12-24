package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

// The access level is the caller's own.
public record ProjectResponse(
        long id,
        String name,
        @Nullable String description,
        AccessLevel accessLevel,
        Instant createdAt,
        Instant modifiedAt) {}
