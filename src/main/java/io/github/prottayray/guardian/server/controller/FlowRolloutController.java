package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.responsedto.FlowRolloutResponse;
import io.github.prottayray.guardian.server.service.FlowRolloutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Connected instances", description = "Which running services use this server")
@RestController
@RequiredArgsConstructor
public class FlowRolloutController {

    private final FlowRolloutService flowRolloutService;

    @GetMapping(ApiPaths.FLOW_ROLLOUT)
    @Operation(
            operationId = "getFlowRollout",
            summary = "Say how many instances already have the current settings of a flow",
            description = "Ask again every few seconds after a change until all connected instances have it.")
    FlowRolloutResponse get(@PathVariable long flowId, @PathVariable long environmentId, SessionIdentity identity) {
        return flowRolloutService.get(flowId, environmentId, identity);
    }
}
