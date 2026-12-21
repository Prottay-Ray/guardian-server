package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SetPasswordRequest(
        @NotNull Long userId,
        @NotBlank @Size(max = Limits.PASSWORD_TOKEN_LENGTH) String token,

        @NotBlank @Size(min = Limits.MIN_PASSWORD_LENGTH, max = Limits.MAX_PASSWORD_LENGTH) String password) {

    @Override
    public String toString() {
        return "SetPasswordRequest[userId=" + userId + "]";
    }
}
