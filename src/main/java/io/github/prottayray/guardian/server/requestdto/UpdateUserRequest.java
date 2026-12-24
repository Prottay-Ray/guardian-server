package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) String displayName,

        UserRole role,
        UserStatus status) {

    public boolean changesAccess() {
        return role != null || status != null;
    }
}
