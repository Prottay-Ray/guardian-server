package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import org.jspecify.annotations.Nullable;

// A null field does not restrict the result. The environment narrows what counts as published.
public record FlowFilter(
        @Nullable String name,
        @Nullable FlowStatus status,
        @Nullable Boolean published,
        @Nullable Long environmentId,
        @Nullable FlowVersionStatus newestVersionStatus,
        @Nullable Long serviceId,
        @Nullable Long projectId,
        @Nullable Boolean sharedWithMe) {}
