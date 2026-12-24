package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.UserStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record MemberResponse(
        long userId,
        String displayName,
        String email,
        UserStatus status,
        AccessLevel accessLevel,
        @Nullable Long modifiedBy,
        @Nullable String modifiedByName,
        Instant modifiedAt) {}
