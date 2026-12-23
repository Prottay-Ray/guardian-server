package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EntityStatus;

public record DeliverableVersion(
        Long versionId, Long flowId, String flowName, EntityStatus flowStatus, Long publishedVersionId) {}
