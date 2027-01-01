package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record SetPasswordRequest(
        @NotNull Long userId,
        @NotBlank @Size(max = Limits.PASSWORD_TOKEN_LENGTH) String token,

        @Schema(description = "Only needed for a link that was emailed")
        @Pattern(regexp = ValidationPatterns.PASSWORD_CODE) @Nullable String code,

        @NotBlank @Size(min = Limits.MIN_PASSWORD_LENGTH, max = Limits.MAX_PASSWORD_LENGTH) String password) {

    @Override
    public String toString() {
        return "SetPasswordRequest[userId=" + userId + "]";
    }
}
