package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.repository.AgentTokenRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Ends what a person allowed a program in the browser, when no person does. In the console, AgentTokenService does it.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AgentGrantEndingService {

    private final AgentTokenRepository tokens;
    private final AuditService audit;
    private final Clock clock;

    public void endByProgram(long tokenId) {
        tokens.findLocked(tokenId).filter(token -> !token.isRevoked()).ifPresent(token -> {
            token.revoke(token.getUserId(), clock.instant());
            audit.record(ending(token), AuditOrigin.current().by(token.getUserId()));
            log.info("The program of agent token {} ended it", tokenId);
        });
    }

    public void endStolen(long tokenId) {
        tokens.findLocked(tokenId).filter(token -> !token.isRevoked()).ifPresent(token -> {
            token.revoke(null, clock.instant());
            audit.record(ending(token), AuditOrigin.current().bySystem(SystemPart.AGENT_SIGN_IN));
            log.warn("Ended agent token {}, because something that works once was used twice", tokenId);
        });
    }

    private static AuditEntry ending(AgentToken token) {
        return AuditEntry.of(AuditAction.AGENT_TOKEN_REVOKED, token.getId()).affecting(token.getUserId());
    }
}
