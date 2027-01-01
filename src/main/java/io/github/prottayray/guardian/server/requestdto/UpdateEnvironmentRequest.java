package io.github.prottayray.guardian.server.requestdto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record UpdateEnvironmentRequest(
        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) @Nullable String name,

        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description,
        @Nullable EntityStatus status,

        @Schema(description = "Whether only managers and administrators change what runs there")
        @JsonProperty("protected")
        @Nullable Boolean isProtected) {}
