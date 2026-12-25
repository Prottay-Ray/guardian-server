package io.github.prottayray.guardian.server.entity;

import jakarta.persistence.Embeddable;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/*
 * Someone a setting is for, and from when they start new runs with its version. Until then, and when the version cannot
 * be used, they start new runs with the previous one. There is none when the flow did not run for them before.
 */
@Embeddable
public record SettingAudience(
        Long flowId,
        Long environmentId,
        String audienceId,
        Instant effectiveAt,
        @Nullable Long previousVersionId) {

    // Everyone who has no setting of their own.
    public static final String WHOLE_ENVIRONMENT = "";
}
