package io.github.prottayray.guardian.server.requestdto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record CreateEnvironmentRequest(
        @NotBlank @Size(max = Limits.NAME_LENGTH) String name,
        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description,

        @Schema(description = "Whether only managers and administrators change what runs there. False when missing")
        @JsonProperty("protected")
        @Nullable Boolean isProtected) {}
