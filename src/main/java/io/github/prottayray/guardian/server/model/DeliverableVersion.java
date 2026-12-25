package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record DeliverableVersion(
        Long versionId,
        Long flowId,
        String flowName,
        Boolean enabled,
        EnforcementMode enforcementMode,
        Long publishedVersionId,
        Instant effectiveAt,
        @Nullable Long previousVersionId) {}
