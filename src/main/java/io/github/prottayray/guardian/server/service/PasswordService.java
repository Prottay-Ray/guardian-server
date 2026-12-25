package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.WrongPasswordException;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.PasswordTokenRepository;
import io.github.prottayray.guardian.server.requestdto.ChangePasswordRequest;
import io.github.prottayray.guardian.server.requestdto.ReauthenticateRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordService {

    private final AppUserRepository users;
    private final PasswordTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final SignInPolicyService policy;
    private final AuditService audit;

    @Transactional(noRollbackFor = WrongPasswordException.class)
    public void change(long userId, ChangePasswordRequest request, HttpSession session) {
        AppUser user = users.findByIdForUpdate(userId).orElseThrow(() -> new ResourceNotFoundException("User"));
        policy.requirePasswordUse(user);
        requireMatch(request.currentPassword(), user, "The current password is incorrect");
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        audit.record(AuditEntry.of(AuditAction.PASSWORD_CHANGED, userId));
        tokens.delete(userId);
        sessionService.end(session);
        log.info("User {} changed their password", userId);
    }

    @Transactional(noRollbackFor = WrongPasswordException.class)
    public void reauthenticate(long userId, ReauthenticateRequest request, HttpSession session) {
        AppUser user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User"));
        policy.requirePasswordUse(user);
        requireMatch(request.password(), user, "The password is incorrect");
        sessionService.markAuthenticated(session);
        log.info("User {} confirmed their password", userId);
    }

    private void requireMatch(String password, AppUser user, String message) {
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            audit.record(AuditEntry.of(AuditAction.PASSWORD_CHECK_FAILED, user.getId()));
            throw new WrongPasswordException(message);
        }
    }
}
