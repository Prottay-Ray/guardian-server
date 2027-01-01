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

public record PublicationCheckRequest(
        @NotNull Long versionId,

        @Schema(description = "Empty for the whole environment") @Size(max = Limits.AUDIENCES_PER_SETTING) @Nullable List<@NotNull @Pattern(regexp = ValidationPatterns.AUDIENCE_ID) String> audienceIds,

        @Schema(
                description = "The planned mode. MONITORED_BY_SERVICE is left out for every mode but ENFORCE, and "
                        + "REQUEST_IN_OTHER_FLOW for CONTEXT_ONLY. Without a mode, both are there")
        @Nullable EnforcementMode enforcementMode) {

    public PublicationCheckRequest {
        audienceIds = Objects.requireNonNullElse(audienceIds, List.of());
    }

    public boolean checksRequests() {
        return enforcementMode != EnforcementMode.CONTEXT_ONLY;
    }

    public boolean canEnforce() {
        return enforcementMode == null || enforcementMode == EnforcementMode.ENFORCE;
    }
}
