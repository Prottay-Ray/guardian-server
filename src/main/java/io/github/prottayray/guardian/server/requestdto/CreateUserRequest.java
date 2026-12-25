package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Objects;

public record CreateUserRequest(
        @NotBlank @Email @Size(max = Limits.EMAIL_LENGTH) String email,
        @NotBlank @Size(max = Limits.NAME_LENGTH) String displayName,
        @NotNull UserRole role,

        @Schema(
                description =
                        "Whether an administrator keeps a password while single sign-on is on. No when it is left out")
        Boolean emergency) {

    public CreateUserRequest {
        emergency = Objects.requireNonNullElse(emergency, false);
    }
}
