package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.NetworkRange;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Limits how often passwords can be tried. The low limit is for an account and an address together, so that nobody can
 * lock others out from another place. The one for an account alone only stops somebody with very many addresses.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignInLimitService {

    private final RateLimitService limits;

    // In this order, because whoever is stopped by one limit must not use up the next one.
    public void check(String account, String clientAddress) {
        limits.check(RateLimitedAction.LOGIN, RateLimitScope.IP, clientAddress);
        limits.check(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT_AND_IP, both(account, clientAddress));
        limits.check(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT, account);
    }

    // Nobody checked the password. Otherwise people who try again during an outage would be locked out after it.
    public void takeBack(String account, String clientAddress) {
        limits.takeBack(RateLimitedAction.LOGIN, RateLimitScope.IP, clientAddress);
        limits.takeBack(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT_AND_IP, both(account, clientAddress));
        limits.takeBack(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT, account);
        log.debug("Took back a sign-in that nobody could check");
    }

    // The failures of others stay. Otherwise they could go on whenever the person signs in.
    public void succeed(String account, String clientAddress) {
        limits.reset(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT_AND_IP, both(account, clientAddress));
        limits.takeBack(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT, account);
    }

    // An email address has no space.
    private static String both(String account, String clientAddress) {
        return NetworkRange.clientOf(clientAddress) + " " + account;
    }
}
