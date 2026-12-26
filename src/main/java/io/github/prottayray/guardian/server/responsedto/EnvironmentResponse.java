package io.github.prottayray.guardian.server.responsedto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.EnvironmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record EnvironmentResponse(
        long id,
        String name,
        @Nullable String description,
        EnvironmentType type,
        EntityStatus status,

        @Schema(
                description =
                        "Whether only managers and administrators change what runs there. Always true for Production")
        @JsonProperty("protected")
        boolean isProtected,

        Instant createdAt,
        Instant modifiedAt) {}
