package io.github.prottayray.guardian.server.responsedto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

public record InvitedUserResponse(
        @JsonUnwrapped UserResponse user,

        @Schema(description = "Null when email is off, because the administrator then creates the link separately")
        @Nullable PasswordLinkResponse passwordLink) {}
