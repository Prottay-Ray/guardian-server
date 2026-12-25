package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.exception.SsoException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SsoIdentity;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Not in a transaction, so that a refused sign-in is recorded although nothing of it is kept.
@Slf4j
@Service
@RequiredArgsConstructor
public class SsoSignInService {

    private final SsoAccountService accounts;
    private final SignInAuditService signInAudit;

    // With an ID, the person confirms who they are and has to be that user.
    public Caller signIn(SsoIdentity identity, @Nullable Long confirmedUserId) {
        try {
            return accounts.signIn(identity, confirmedUserId);
        } catch (SsoException exception) {
            log.warn("Refused a person of the identity provider: {}", exception.getProblem());
            signInAudit.recordFailure(Objects.requireNonNullElse(identity.email(), ""));
            throw exception;
        }
    }
}
