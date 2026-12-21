package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import java.time.Instant;

public record VersionResponse(
        long id,
        long flowId,
        int version,
        long revision,
        FlowVersionStatus status,
        boolean contextPropagationEnabled,
        EnforcementMode enforcementMode,
        Long createdBy,
        Long modifiedBy,
        Instant createdAt,
        Instant modifiedAt) {}
