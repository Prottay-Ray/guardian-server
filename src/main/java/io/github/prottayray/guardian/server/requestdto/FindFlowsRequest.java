package io.github.prottayray.guardian.server.requestdto;

import org.jspecify.annotations.Nullable;

public record FindFlowsRequest(
        @Nullable String name,
        @Nullable Long projectId,
        @Nullable String cursor) {}
