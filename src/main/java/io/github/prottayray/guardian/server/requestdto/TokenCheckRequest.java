package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TokenCheckRequest(
        @NotNull Long userId,
        @NotBlank @Size(max = Limits.PASSWORD_TOKEN_LENGTH) String token) {

    @Override
    public String toString() {
        return "TokenCheckRequest[userId=" + userId + "]";
    }
}
