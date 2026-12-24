package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import org.jspecify.annotations.Nullable;

// The access level is null for someone who is not a member yet.
public record MemberCandidateResponse(
        long userId,
        String displayName,
        String email,
        @Nullable AccessLevel accessLevel) {}
