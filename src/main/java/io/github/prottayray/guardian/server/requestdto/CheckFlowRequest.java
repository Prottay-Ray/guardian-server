package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.model.AgentGraph;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

// The arguments of the tool check_flow. An existing flow is enough, because its person may not see the project.
public record CheckFlowRequest(
        @Nullable Long projectId,
        @Nullable Long flowId,
        @NotNull @Valid AgentGraph graph) {}
