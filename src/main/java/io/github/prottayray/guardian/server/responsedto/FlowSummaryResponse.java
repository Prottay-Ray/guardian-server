package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;

// The published version is absent from the snapshot when it no longer includes the calling service.
public record FlowSummaryResponse(
        long id, String name, boolean enabled, EnforcementMode enforcementMode, long publishedVersionId) {}
