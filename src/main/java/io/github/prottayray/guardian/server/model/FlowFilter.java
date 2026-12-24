package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;

// A null field does not restrict the result.
public record FlowFilter(
        String name, EntityStatus status, Boolean published, FlowVersionStatus newestVersionStatus, Long serviceId) {}
