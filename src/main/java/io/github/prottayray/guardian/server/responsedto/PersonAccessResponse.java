package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.UserStatus;
import java.util.List;

// The access level is the highest of all grants, which is the one that counts.
public record PersonAccessResponse(
        long userId,
        String displayName,
        String email,
        UserStatus status,
        AccessLevel accessLevel,
        List<GrantedAccessResponse> grants) {}
