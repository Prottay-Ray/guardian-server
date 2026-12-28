package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.NewRuns;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/*
 * Someone a setting is for, and the version before its version. While the setting waits, they start new runs with the
 * previous version, and the fallback is what an instance uses that cannot use this one. After the start, the previous
 * version is the fallback. There is no previous version when the flow did not run for them before.
 */
@Embeddable
public record SettingAudience(
        Long flowId,
        Long environmentId,
        String audienceId,
        @Nullable Long previousVersionId,

        @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM) @Nullable EnforcementMode previousEnforcementMode,

        @Nullable Long fallbackVersionId) {

    // Everyone who has no setting of their own.
    public static final String WHOLE_ENVIRONMENT = "";

    boolean isWholeEnvironment() {
        return WHOLE_ENVIRONMENT.equals(audienceId);
    }

    static SettingAudience planned(FlowSetting setting, String audienceId, NewRuns runs) {
        return setting.isWaiting()
                ? new SettingAudience(
                        setting.getFlowId(),
                        setting.getEnvironmentId(),
                        audienceId,
                        runs.versionId(),
                        runs.mode(),
                        runs.fallbackVersionId())
                : new SettingAudience(
                        setting.getFlowId(),
                        setting.getEnvironmentId(),
                        audienceId,
                        runs.fallbackVersionId(),
                        null,
                        null);
    }

    SettingAudience started(Long versionId) {
        Long before = versionId.equals(previousVersionId) ? fallbackVersionId : previousVersionId;
        return new SettingAudience(flowId, environmentId, audienceId, before, null, null);
    }
}
