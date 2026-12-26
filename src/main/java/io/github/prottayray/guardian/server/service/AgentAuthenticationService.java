package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.AgentSecret;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.repository.AgentTokenRepository;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Every request checks the token and the account again, so revoking either works at once.
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentAuthenticationService {

    private static final Duration USE_PRECISION = Duration.ofMinutes(1);

    private final AgentTokenRepository tokens;
    private final AppUserRepository users;
    private final SignInPolicyService policy;
    private final RateLimitService rateLimits;
    private final Clock clock;

    @Transactional
    public Optional<Caller> authenticate(String secret, String address) {
        Instant now = clock.instant();
        return tokens.findByTokenHash(new AgentSecret(secret).hash())
                .filter(token -> !token.isRevoked() && !token.isExpiredAt(now) && !token.isOutdatedAt(now))
                .flatMap(token -> users.findById(token.getUserId())
                        .filter(token::belongsTo)
                        .filter(person -> !policy.mustSignInAgain(person))
                        .map(person -> accept(token, person, address, now)));
    }

    private Caller accept(AgentToken token, AppUser person, String address, Instant now) {
        rateLimits.check(RateLimitedAction.AGENT_REQUEST, RateLimitScope.AGENT_TOKEN, Long.toString(token.getId()));
        Caller agent =
                new Caller(person.getId(), person.getAuthenticationVersion(), person.isAdmin(), token.toAccess());
        NetworkRange.parseAddress(address.replaceFirst("%.*", ""))
                .ifPresent(from -> tokens.recordUse(token.getId(), from, now, now.minus(USE_PRECISION)));
        log.debug("Agent token {} acts for user {}", token.getId(), person.getId());
        return agent;
    }
}
