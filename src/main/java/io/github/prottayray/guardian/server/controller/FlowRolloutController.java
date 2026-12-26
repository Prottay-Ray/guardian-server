package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.PublicationCheckRequest;
import io.github.prottayray.guardian.server.responsedto.FlowRolloutResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationCheckResponse;
import io.github.prottayray.guardian.server.service.FlowRolloutService;
import io.github.prottayray.guardian.server.service.PublicationWarningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Connected instances", description = "Which running services use this server")
@RestController
@RequiredArgsConstructor
public class FlowRolloutController {

    private final FlowRolloutService flowRolloutService;
    private final PublicationWarningService publicationWarningService;

    @GetMapping(ApiPaths.FLOW_ROLLOUT)
    @Operation(
            operationId = "getFlowRollout",
            summary = "Say how many instances already have the current settings of a flow, and what does not work",
            description = "Ask again every few seconds after a change until all connected instances have it. Also says "
                    + "what their problems with the flow are, and when each stage last got a request.")
    FlowRolloutResponse get(@PathVariable long flowId, @PathVariable long environmentId, Caller caller) {
        return flowRolloutService.get(flowId, environmentId, caller);
    }

    @GetMapping(ApiPaths.PUBLICATION_CHECK)
    @Operation(
            operationId = "checkPublication",
            summary = "Say what connected instances could not do with a version, before it is published",
            description = "Leave audienceIds empty for the whole environment. Does not check the version itself.")
    PublicationCheckResponse check(
            @PathVariable long flowId,
            @PathVariable long environmentId,
            @ParameterObject @Valid PublicationCheckRequest request,
            Caller caller) {
        return publicationWarningService.check(flowId, environmentId, request, caller);
    }
}
