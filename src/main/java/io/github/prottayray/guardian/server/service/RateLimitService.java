package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.repository.RateLimitRepository;
import io.github.prottayray.guardian.server.util.Hashing;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final RateLimitRepository attempts;
    private final AuthProperties properties;

    public void check(RateLimitedAction action, RateLimitScope scope, String subject) {
        int limit = limitOf(action, scope);
        long count = attempts.increment(action, scope, keyOf(scope, subject), properties.rateLimitWindow());
        if (count > limit) {
            log.warn("Rate limit of {} attempts reached for {} per {}", limit, action, scope);
            throw new ApiException(ErrorCode.RATE_LIMITED, "Too many attempts, try again later");
        }
    }

    public void reset(RateLimitedAction action, RateLimitScope scope, String subject) {
        attempts.reset(action, scope, keyOf(scope, subject));
    }

    private int limitOf(RateLimitedAction action, RateLimitScope scope) {
        if (scope == RateLimitScope.IP) {
            return action == RateLimitedAction.SSO ? properties.ssoAttemptsPerIp() : properties.attemptsPerIp();
        }
        if (scope == RateLimitScope.AGENT_TOKEN) {
            return properties.requestsPerAgent();
        }
        if (scope == RateLimitScope.PERSON) {
            return properties.triesPerPerson();
        }
        return action == RateLimitedAction.FORGOT_PASSWORD
                ? properties.requestedEmailsPerAccount()
                : properties.attemptsPerAccount();
    }

    private static String keyOf(RateLimitScope scope, String subject) {
        return scope == RateLimitScope.ACCOUNT ? Hashing.sha256Hex(subject) : subject;
    }
}
