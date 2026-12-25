package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ServiceInstanceResponse(
        @Schema(description = "Changes when the instance starts again, unless the service sets it")
        String id,

        @Schema(description = "Whether it sent a request in the last 90 seconds")
        boolean connected,

        Instant lastSeenAt,

        @Schema(description = "From where it connected last. Compare it with the allowed networks")
        String address,

        @Nullable String audienceId,
        long credentialId,

        @Schema(description = "Null when the client is not a known SDK", example = "guardian-java-sdk") @Nullable String sdkName,

        @Schema(example = "1.4.0") @Nullable String sdkVersion) {}
