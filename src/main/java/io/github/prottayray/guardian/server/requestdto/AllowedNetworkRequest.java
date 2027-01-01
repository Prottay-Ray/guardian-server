package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.util.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record AllowedNetworkRequest(
        @Schema(description = "An address or a range, IPv4 or IPv6", example = "10.0.0.0/8")
        @NotBlank @Size(max = Limits.NAME_LENGTH) String network,

        @Size(max = Limits.NAME_LENGTH) @Nullable String description) {

    public AllowedNetworkRequest {
        description = Texts.blankToNull(description);
    }
}
