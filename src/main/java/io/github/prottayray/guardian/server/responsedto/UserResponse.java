package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record UserResponse(
        long id,
        String email,
        String displayName,
        UserRole role,
        UserStatus status,

        @Schema(description = "Signs in with single sign-on, so there is no password")
        boolean linked,

        @Schema(description = "Keeps a password while single sign-on is on, for when the provider is down")
        boolean emergency,

        @Nullable Instant lastLoginAt,
        Instant createdAt,
        Instant modifiedAt) {}
