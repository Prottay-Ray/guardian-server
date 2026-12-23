package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;

public record VersionSummaryResponse(long id, int version, FlowVersionStatus status) {}
