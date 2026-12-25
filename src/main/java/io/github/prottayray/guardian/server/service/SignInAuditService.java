package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.RateLimitRepository;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Anyone can fail to sign in, so the number of entries is limited. The two kinds have separate limits: whoever tries
 * made-up addresses must not be able to hide attempts on a real account.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignInAuditService {

    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int FAILURES_OF_ACCOUNTS = 500;
    private static final int OTHER_FAILURES = 100;

    private final AppUserRepository users;
    private final RateLimitRepository attempts;
    private final AuditService audit;

    // An unknown address is not kept. It could be a password that somebody typed into the wrong field.
    @Transactional
    public void recordFailure(String email) {
        Long userId = users.findByEmail(email).map(AppUser::getId).orElse(null);
        int limit = userId == null ? OTHER_FAILURES : FAILURES_OF_ACCOUNTS;
        long count = attempts.increment(
                RateLimitedAction.RECORD_FAILED_LOGIN,
                RateLimitScope.ACCOUNT,
                userId == null ? "unknown" : "known",
                WINDOW);
        if (count <= limit) {
            audit.record(AuditEntry.of(AuditAction.SIGN_IN_FAILED, userId));
        } else if (count == limit + 1) {
            audit.record(AuditEntry.of(AuditAction.SIGN_IN_FAILURES_OMITTED, null));
        }
        log.debug("Failed sign-in {} of this hour, up to {} are recorded", count, limit);
    }

    @Transactional
    public void recordSignOut(SessionIdentity identity) {
        audit.recordByUser(AuditAction.SIGNED_OUT, identity.userId());
        log.info("User {} signed out", identity.userId());
    }
}
