package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

// Without audience IDs, the setting applies to the whole environment.
public record FlowSettingResponse(
        long id,
        long environmentId,
        List<String> audienceIds,
        long versionId,
        int version,
        EnforcementMode enforcementMode,
        boolean enabled,
        long revision,

        @Schema(description = "Whether the version, mode and audiences above apply already, or wait")
        SettingStartResponse start,

        long publishedBy,
        @Nullable String publishedByName,

        @Schema(description = "The agent that did it for the person. Null when the person did it") @Nullable AgentResponse publishedByAgent,

        Instant publishedAt,
        long modifiedBy,
        @Nullable String modifiedByName,

        @Schema(description = "The agent that did it for the person. Null when the person did it") @Nullable AgentResponse modifiedByAgent,

        Instant modifiedAt) {}
