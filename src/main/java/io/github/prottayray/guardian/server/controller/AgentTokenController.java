package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.CreateAgentTokenRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.AgentOptionsResponse;
import io.github.prottayray.guardian.server.responsedto.AgentTokenResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.IssuedAgentTokenResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.AgentTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Agent tokens", description = "Tokens with which coding agents act for a person, at the MCP server only")
@RestController
@RequestMapping(ApiPaths.AGENT_TOKENS)
@RequiredArgsConstructor
public class AgentTokenController {

    private final AgentTokenService agentTokenService;

    @GetMapping("/options")
    @Operation(operationId = "getAgentOptions", summary = "Tell whether and where coding agents can connect")
    AgentOptionsResponse options() {
        return agentTokenService.options();
    }

    @GetMapping
    @Operation(
            operationId = "listOwnAgentTokens",
            summary = "List your own tokens",
            description = "Newest first, with the ones that no longer work.")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<AgentTokenResponse> listOwn(@ParameterObject @Valid CursorPageRequest page, Caller caller) {
        return agentTokenService.listOwn(page, caller);
    }

    @GetMapping("/all")
    @AdminOnly
    @Operation(
            operationId = "listAgentTokens",
            summary = "List the tokens of everyone",
            description = "Newest first. With `userId`, only the ones of this person.")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<AgentTokenResponse> list(
            @RequestParam(required = false) Long userId,
            @ParameterObject @Valid CursorPageRequest page,
            Caller caller) {
        return agentTokenService.list(userId, page, caller);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresRecentAuthentication
    @Operation(
            operationId = "createAgentToken",
            summary = "Create a token for a coding agent",
            description = "The token is only returned here. It never gives more than your own rights, and nothing that "
                    + "changes what runs in Production and other protected environments. Only an administrator can set "
                    + "`readsAuditLog`.")
    @ApiErrors({ErrorCode.AGENTS_DISABLED, ErrorCode.NOT_FOUND})
    IssuedAgentTokenResponse create(@Valid @RequestBody CreateAgentTokenRequest request, Caller caller) {
        return agentTokenService.create(request, caller);
    }

    @PostMapping("/{tokenId}/revoke")
    @Operation(
            operationId = "revokeAgentToken",
            summary = "End a token at once",
            description = "Your own, or as an administrator any. Ending it again changes nothing.")
    AgentTokenResponse revoke(@PathVariable long tokenId, Caller caller) {
        return agentTokenService.revoke(tokenId, caller);
    }
}
