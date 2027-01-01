package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record PublishRequest(
        @NotNull Long versionId,

        @Schema(description = "Leave empty to publish to the whole environment")
        @Size(max = Limits.AUDIENCES_PER_SETTING) List<@NotNull @Pattern(regexp = ValidationPatterns.AUDIENCE_ID) String> audienceIds,

        @Schema(defaultValue = "MONITOR") EnforcementMode enforcementMode,
        @Schema(defaultValue = "true") Boolean enabled,
        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String comment) {

    public PublishRequest {
        audienceIds = Objects.requireNonNullElse(audienceIds, List.of());
        enforcementMode = Objects.requireNonNullElse(enforcementMode, EnforcementMode.MONITOR);
        enabled = Objects.requireNonNullElse(enabled, true);
    }
}
