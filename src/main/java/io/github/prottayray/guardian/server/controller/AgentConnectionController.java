package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.CreateAgentTokenRequest;
import io.github.prottayray.guardian.server.responsedto.AgentConnectionAnswerResponse;
import io.github.prottayray.guardian.server.responsedto.AgentConnectionResponse;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.AgentConnectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Agent connections", description = "Programs that ask in the browser to act for a person")
@RestController
@RequestMapping(ApiPaths.AGENT_CONNECTIONS)
@RequiredArgsConstructor
public class AgentConnectionController {

    private final AgentConnectionService agentConnectionService;

    @GetMapping("/{requestId}")
    @Operation(
            operationId = "getAgentConnection",
            summary = "Show what a program asks for",
            description =
                    "The ID is `request` in the address of the page. It is not found after ten minutes, and after "
                            + "the first answer.")
    @ApiErrors(ErrorCode.NOT_FOUND)
    AgentConnectionResponse get(@PathVariable String requestId) {
        return agentConnectionService.describe(requestId);
    }

    @PostMapping("/{requestId}/approve")
    @RequiresRecentAuthentication
    @Operation(
            operationId = "approveAgentConnection",
            summary = "Let a program act for you",
            description = "With the same limits as a token that you create yourself. It appears in the list of your "
                    + "tokens as soon as the program connects. Only an administrator can set `readsAuditLog`.")
    @ApiErrors(ErrorCode.NOT_FOUND)
    AgentConnectionAnswerResponse approve(
            @PathVariable String requestId, @Valid @RequestBody CreateAgentTokenRequest request, Caller caller) {
        return agentConnectionService.approve(requestId, request, caller);
    }

    @PostMapping("/{requestId}/deny")
    @Operation(operationId = "denyAgentConnection", summary = "Refuse what a program asks for")
    @ApiErrors(ErrorCode.NOT_FOUND)
    AgentConnectionAnswerResponse deny(@PathVariable String requestId, Caller caller) {
        return agentConnectionService.deny(requestId, caller);
    }
}
