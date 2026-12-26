package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.repository.RateLimitRepository;
import io.github.prottayray.guardian.server.util.Hashing;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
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

    // For an attempt that failed because of the server. The failure itself is what the caller has to hear about.
    public void takeBack(RateLimitedAction action, RateLimitScope scope, String subject) {
        try {
            attempts.takeBack(action, scope, keyOf(scope, subject));
        } catch (DataAccessException exception) {
            log.warn("An attempt of {} still counts. {}", action, DataFailures.describe(exception));
        }
    }

    public void reset(RateLimitedAction action, RateLimitScope scope, String subject) {
        attempts.reset(action, scope, keyOf(scope, subject));
    }

    private int limitOf(RateLimitedAction action, RateLimitScope scope) {
        if (scope == RateLimitScope.IP) {
            return limitPerAddress(action);
        }
        if (scope == RateLimitScope.AGENT_TOKEN) {
            return properties.requestsPerAgent();
        }
        if (scope == RateLimitScope.PERSON) {
            return properties.triesPerPerson();
        }
        return scope == RateLimitScope.ACCOUNT ? limitPerAccount(action) : properties.attemptsPerAccount();
    }

    private int limitPerAccount(RateLimitedAction action) {
        if (action == RateLimitedAction.LOGIN) {
            return properties.signInsPerAccount();
        }
        return action == RateLimitedAction.FORGOT_PASSWORD
                ? properties.requestedEmailsPerAccount()
                : properties.attemptsPerAccount();
    }

    private int limitPerAddress(RateLimitedAction action) {
        if (action == RateLimitedAction.SSO) {
            return properties.ssoAttemptsPerIp();
        }
        return action == RateLimitedAction.AGENT_SIGN_IN ? properties.agentSignInsPerIp() : properties.attemptsPerIp();
    }

    private static String keyOf(RateLimitScope scope, String subject) {
        if (scope == RateLimitScope.IP) {
            return NetworkRange.clientOf(subject);
        }
        boolean namesAccount = scope == RateLimitScope.ACCOUNT || scope == RateLimitScope.ACCOUNT_AND_IP;
        return namesAccount ? Hashing.sha256Hex(subject) : subject;
    }
}
