package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = Limits.EMAIL_LENGTH) String email) {

    @Override
    public String toString() {
        return "ForgotPasswordRequest[]";
    }
}
