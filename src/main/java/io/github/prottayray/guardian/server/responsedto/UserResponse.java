package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record UserResponse(
        long id,
        String email,
        String displayName,
        UserRole role,
        UserStatus status,
        @Nullable Instant lastLoginAt,
        Instant createdAt,
        Instant modifiedAt) {}
