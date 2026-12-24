package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.PasswordLinkDelivery;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record PasswordLinkResponse(
        PasswordLinkDelivery delivery,

        @Schema(description = "Null when the link was emailed") @Nullable String url,

        Instant expiresAt) {

    @Override
    public String toString() {
        return "PasswordLinkResponse[delivery=" + delivery + ", expiresAt=" + expiresAt + "]";
    }
}
