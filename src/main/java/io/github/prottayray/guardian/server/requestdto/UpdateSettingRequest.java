package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

// Replaces the whole setting, so nothing has a default that could switch a flow on by accident.
public record UpdateSettingRequest(
        @NotNull Long revision,
        @NotNull Long versionId,

        @NotNull @Size(max = Limits.AUDIENCES_PER_SETTING) List<@NotNull @Pattern(regexp = ValidationPatterns.AUDIENCE_ID) String> audienceIds,

        @NotNull EnforcementMode enforcementMode,
        @NotNull Boolean enabled,
        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String comment) {}
