package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AgentRenewal;
import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.AgentCode;
import io.github.prottayray.guardian.server.model.AgentConsent;
import io.github.prottayray.guardian.server.model.AgentGrant;
import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import io.github.prottayray.guardian.server.model.AgentSecret;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.repository.AgentSignInRepository;
import io.github.prottayray.guardian.server.repository.AgentTokenRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.util.Hashing;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Tokens of programs that a person let connect in the browser: the first one and the next ones.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = OAuth2AuthenticationException.class)
public class AgentGrantService {

    private final AgentSignInRepository signIns;
    private final AgentTokenRepository tokens;
    private final AppUserRepository users;
    private final AgentGrantEndingService endings;
    private final SignInPolicyService policy;
    private final AuditService audit;
    private final Clock clock;

    // The code is used up inside of the transaction. So there is never a second token for it, and it always leads to
    // the one that has to end when it comes again.
    @Transactional
    public void issue(String code, AgentSecret access, Instant accessExpiresAt, AgentRefreshSecret refresh) {
        AgentConsent consent = signIns.findCode(code)
                .filter(found -> !found.isUsed())
                .map(AgentCode::consent)
                .orElseThrow(AgentGrantService::invalidGrant);
        AgentToken token = create(
                consent,
                access,
                new AgentRenewal(
                        consent.signIn().client().name(),
                        Hashing.sha256Hex(consent.signIn().clientId()),
                        accessExpiresAt,
                        refresh));
        audit.record(
                AuditEntry.of(AuditAction.AGENT_TOKEN_CREATED, token.getId())
                        .affecting(consent.userId())
                        .changing(Map.of(), AuditMapper.describe(token)),
                AuditOrigin.current().by(consent.userId()));
        if (!signIns.useCode(code, token.getId())) {
            throw invalidGrant();
        }
        log.info("User {} got agent token {} in the browser", consent.userId(), token.getId());
    }

    private AgentToken create(AgentConsent consent, AgentSecret access, AgentRenewal renewal) {
        AppUser owner = users.findById(consent.userId())
                .filter(AppUser::isActive)
                .filter(user -> user.getAuthenticationVersion() == consent.authenticationVersion())
                .orElseThrow(AgentGrantService::invalidGrant);
        Duration lifetime = Duration.ofMillis(consent.lifetimeMs());
        return tokens.save(new AgentToken(owner, consent.tokenName(), access.hash(), clock.instant(), lifetime)
                .limitedTo(consent.projectIds(), consent.readOnly())
                .renewableWith(renewal));
    }

    // Another program sent the code, so whoever has it cannot use it any more either.
    public void refuse(String code) {
        signIns.useCode(code, AgentCode.NO_TOKEN);
        log.warn("A code came from another program than the one it was for");
    }

    // Whoever sends a token for renewing that was already used has a stolen one, or somebody else has. Nobody can tell
    // which, so everything ends.
    public Optional<AgentGrant> findRenewable(AgentRefreshSecret refresh) {
        AgentToken token = tokens.findByRenewalRefreshFamilyHash(refresh.familyHash())
                .filter(this::isUsable)
                .orElse(null);
        if (token == null) {
            return Optional.empty();
        }
        if (!refresh.hash().equals(token.getRenewal().getRefreshHash())) {
            endings.endStolen(token.getId());
            return Optional.empty();
        }
        return Optional.of(toGrant(token));
    }

    public void renew(AgentGrant grant, AgentSecret access, Instant accessExpiresAt, AgentRefreshSecret refresh) {
        AgentToken token =
                tokens.findLocked(grant.tokenId()).filter(this::isUsable).orElseThrow(AgentGrantService::invalidGrant);
        if (!token.getRenewal().getRefreshHash().equals(grant.refreshHash())) {
            endings.endStolen(token.getId());
            throw invalidGrant();
        }
        token.renew(access, accessExpiresAt, refresh);
        log.debug("Renewed agent token {}", token.getId());
    }

    // For a program that wants to end what it was allowed.
    public Optional<AgentGrant> findBySecret(String secret) {
        return AgentRefreshSecret.parse(secret)
                .flatMap(refresh -> tokens.findByRenewalRefreshFamilyHash(refresh.familyHash()))
                .or(() -> tokens.findByTokenHash(new AgentSecret(secret).hash()).filter(AgentToken::isRenewable))
                .filter(token -> !token.isRevoked())
                .map(AgentGrantService::toGrant);
    }

    private boolean isUsable(AgentToken token) {
        return !token.isRevoked()
                && !token.isExpiredAt(clock.instant())
                && users.findById(token.getUserId())
                        .filter(token::belongsTo)
                        .filter(owner -> !policy.mustSignInAgain(owner))
                        .isPresent();
    }

    private static AgentGrant toGrant(AgentToken token) {
        return new AgentGrant(
                token.getId(),
                token.getRenewal().getClientIdHash(),
                token.getRenewal().getRefreshHash(),
                token.isReadOnly(),
                token.getExpiresAt());
    }

    private static OAuth2AuthenticationException invalidGrant() {
        return new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
    }
}
