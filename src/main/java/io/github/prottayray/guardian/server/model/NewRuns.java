package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import org.jspecify.annotations.Nullable;

/*
 * What an audience starts new runs with now, and what an instance uses that cannot use this version. Without a version,
 * the flow does not run for the audience.
 */
public record NewRuns(
        @Nullable Long versionId,
        @Nullable EnforcementMode mode,
        @Nullable Long fallbackVersionId) {

    public static final NewRuns NONE = new NewRuns(null, null, null);
}
