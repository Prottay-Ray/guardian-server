package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

public record AuthOptionsResponse(
        @Schema(description = "Whether the server sends password links by email")
        boolean emailEnabled,

        @Schema(description = "What to call single sign-on, such as the name of the provider. Null when it is off")
        @Nullable String ssoName,

        @Schema(description = "Whether the provider decides who is an administrator, so that nobody can change it here")
        boolean rolesManaged) {}
