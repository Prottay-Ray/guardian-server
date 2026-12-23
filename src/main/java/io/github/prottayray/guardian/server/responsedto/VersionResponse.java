package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record VersionResponse(
        long id,
        long flowId,
        int version,
        long revision,
        FlowVersionStatus status,
        boolean contextPropagationEnabled,
        EnforcementMode enforcementMode,
        @Nullable Long createdBy,
        @Nullable String createdByName,
        @Nullable Long modifiedBy,
        @Nullable String modifiedByName,
        Instant createdAt,
        Instant modifiedAt) {}
