package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.AgentSecret;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.properties.McpProperties;
import io.github.prottayray.guardian.server.repository.AgentTokenRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.requestdto.CreateAgentTokenRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.AgentOptionsResponse;
import io.github.prottayray.guardian.server.responsedto.AgentTokenResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.IssuedAgentTokenResponse;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// People manage their own tokens, and administrators can see and revoke all.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AgentTokenService {

    private final AgentTokenRepository tokens;
    private final AppUserRepository users;
    private final AgentSelectionService selections;
    private final AgentTokenResponseAssembler responses;
    private final AuditService audit;
    private final GuardianProperties guardian;
    private final McpProperties mcp;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AgentOptionsResponse options() {
        return new AgentOptionsResponse(mcp.enabled(), mcp.addressBelow(guardian.consoleUrl()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPageResponse<AgentTokenResponse> listOwn(CursorPageRequest page, Caller caller) {
        return list(caller.userId(), page, caller);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPageResponse<AgentTokenResponse> list(@Nullable Long userId, CursorPageRequest page, Caller caller) {
        List<AgentToken> rows = tokens.findPage(userId, page.idBeforeCursor(), page.fetchLimit());
        log.debug("Listed {} agent tokens", rows.size());
        return CursorPageResponse.of(rows, page, AgentToken::getId, responses.forTokens(rows, caller));
    }

    public IssuedAgentTokenResponse create(CreateAgentTokenRequest request, Caller caller) {
        if (!mcp.enabled()) {
            throw new ApiException(
                    ErrorCode.AGENTS_DISABLED,
                    "Coding agents cannot connect. An administrator can allow it with GUARDIAN_MCP_ENABLED");
        }
        selections.requireAllowed(request, caller);
        AppUser owner = users.findById(caller.userId()).orElseThrow(() -> new ResourceNotFoundException("User"));
        AgentSecret secret = AgentSecret.generate();
        AgentToken token =
                tokens.save(new AgentToken(owner, request.name(), secret.hash(), clock.instant(), request.lifetime())
                        .limitedTo(request.selection(), request.readOnly())
                        .withAuditLog(request.readsAuditLog()));
        audit.record(AuditEntry.of(AuditAction.AGENT_TOKEN_CREATED, token.getId())
                .affecting(owner.getId())
                .changing(Map.of(), AuditMapper.describe(token)));
        log.info("User {} created agent token {}", caller.userId(), token.getId());
        return new IssuedAgentTokenResponse(responses.toResponse(token, caller), secret.value());
    }

    // Revoking twice is no error, because the token is as dead as the caller wants it.
    public AgentTokenResponse revoke(long id, Caller caller) {
        AgentToken token = tokens.findById(id)
                .filter(row -> caller.admin() || row.getUserId() == caller.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Agent token"));
        if (!token.isRevoked()) {
            token.revoke(caller.userId(), clock.instant());
            audit.record(AuditEntry.of(AuditAction.AGENT_TOKEN_REVOKED, id).affecting(token.getUserId()));
            log.info("User {} revoked agent token {}", caller.userId(), id);
        }
        return responses.toResponse(token, caller);
    }
}
