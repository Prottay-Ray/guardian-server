package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final AppUserRepository users;
    private final PasswordLinkService links;
    private final PasswordEmailService passwordEmails;
    private final SignInPolicyService policy;
    private final AuditService audit;

    // Runs in the background, because the response time would otherwise reveal whether the account exists.
    @Async
    public void sendLink(String email, AuditOrigin origin) {
        users.findByEmail(email)
                .filter(user -> user.getStatus() != UserStatus.INACTIVE)
                .filter(policy::canSetPassword)
                .ifPresentOrElse(
                        user -> {
                            audit.recordSeparately(
                                    AuditEntry.of(AuditAction.PASSWORD_LINK_REQUESTED, user.getId()), origin);
                            passwordEmails.send(user, links.issueOnRequest(user));
                        },
                        () -> log.info("No usable account matches the request for a password link"));
    }
}
