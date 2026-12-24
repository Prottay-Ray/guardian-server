package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;

public record DeliverableVersion(
        Long versionId,
        Long flowId,
        String flowName,
        Boolean enabled,
        EnforcementMode enforcementMode,
        Long publishedVersionId) {}
