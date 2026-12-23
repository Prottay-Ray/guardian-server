package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReauthenticateRequest(
        @NotBlank @Size(max = Limits.MAX_PASSWORD_LENGTH) String password) {

    @Override
    public String toString() {
        return "ReauthenticateRequest[]";
    }
}
