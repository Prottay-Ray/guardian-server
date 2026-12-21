package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;

// The published version is absent from the snapshot when it no longer includes the calling service.
public record FlowSummaryResponse(long id, String name, EntityStatus status, long publishedVersionId) {}
