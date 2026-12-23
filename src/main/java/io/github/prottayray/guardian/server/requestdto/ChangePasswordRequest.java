package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank @Size(max = Limits.MAX_PASSWORD_LENGTH) String currentPassword,

        @NotBlank @Size(min = Limits.MIN_PASSWORD_LENGTH, max = Limits.MAX_PASSWORD_LENGTH) String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[]";
    }
}
