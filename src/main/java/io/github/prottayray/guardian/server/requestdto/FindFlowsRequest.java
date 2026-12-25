package io.github.prottayray.guardian.server.requestdto;

import org.jspecify.annotations.Nullable;

// The arguments of the tool find_flows.
public record FindFlowsRequest(
        @Nullable String name,
        @Nullable Long projectId,
        @Nullable String cursor) {}
