package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import java.time.Instant;

public record UserResponse(
        long id,
        String email,
        String displayName,
        UserRole role,
        UserStatus status,
        Instant lastLoginAt,
        Instant createdAt,
        Instant modifiedAt) {}
