package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.model.AgentGraph;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

// The arguments of the tool check_flow.
public record CheckFlowRequest(
        @NotNull Long projectId, @NotNull @Valid AgentGraph graph) {}
