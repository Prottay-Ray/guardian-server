package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;

// A null field does not restrict the result. The environment narrows what counts as published.
public record FlowFilter(
        String name,
        FlowStatus status,
        Boolean published,
        Long environmentId,
        FlowVersionStatus newestVersionStatus,
        Long serviceId,
        Long projectId,
        Boolean sharedWithMe) {}
