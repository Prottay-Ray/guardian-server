package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record UpdateUserRequest(
        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) @Nullable String displayName,

        @Schema(description = "Not for an account that is linked to the identity provider")
        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Email @Size(max = Limits.EMAIL_LENGTH) @Nullable String email,

        @Nullable UserRole role,
        @Nullable UserStatus status,

        @Schema(description = "Whether an administrator keeps a password while single sign-on is on") @Nullable Boolean emergency) {

    public boolean changesAccess() {
        return role != null || status != null || emergency != null;
    }
}
