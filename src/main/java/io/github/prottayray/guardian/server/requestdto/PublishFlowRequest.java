package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// The arguments of the tool publish_flow.
public record PublishFlowRequest(
        @NotNull Long flowId,
        @NotNull Long versionId,
        @NotNull Long versionRevision,
        @NotNull Long environmentId,
        @NotNull EnforcementMode enforcementMode,

        @Size(max = Limits.AUDIENCES_PER_SETTING) List<@NotNull @Pattern(regexp = ValidationPatterns.AUDIENCE_ID) String> audienceIds,

        Boolean enabled,
        @Nullable Long settingRevision,
        @Nullable @Size(max = Limits.DESCRIPTION_LENGTH) String comment) {

    public PublishFlowRequest {
        audienceIds = Objects.requireNonNullElse(audienceIds, List.of());
        enabled = Objects.requireNonNullElse(enabled, true);
    }
}
