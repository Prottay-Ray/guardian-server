package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RedemptionResult;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.PasswordRedemption;
import io.github.prottayray.guardian.server.model.PendingPasswordLink;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.PasswordTokenRepository;
import io.github.prottayray.guardian.server.requestdto.SetPasswordRequest;
import io.github.prottayray.guardian.server.requestdto.TokenCheckRequest;
import io.github.prottayray.guardian.server.responsedto.TokenCheckResponse;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordRedemptionService {

    private final AppUserRepository users;
    private final PasswordTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final SignInPolicyService policy;
    private final AuditService audit;

    public TokenCheckResponse check(TokenCheckRequest request) {
        Optional<PendingPasswordLink> usable =
                tokens.find(request.userId(), request.token()).filter(link -> isCurrent(request.userId(), link));
        log.debug("Password link of user {} is usable: {}", request.userId(), usable.isPresent());
        return new TokenCheckResponse(
                usable.isPresent(),
                usable.filter(PendingPasswordLink::needsCode).isPresent());
    }

    @Transactional
    public void redeem(SetPasswordRequest request) {
        PasswordRedemption redemption = tokens.redeem(request.userId(), request.token(), request.code());
        if (redemption.result() == RedemptionResult.WRONG_CODE) {
            throw new ApiException(ErrorCode.INVALID_PASSWORD_CODE, "The code is incorrect");
        }
        if (redemption.result() == RedemptionResult.INVALID_LINK) {
            throw invalidLink();
        }
        AppUser user = users.findByIdForUpdate(request.userId()).orElseThrow(PasswordRedemptionService::invalidLink);
        if (!accepts(user, redemption.authenticationVersion())) {
            throw invalidLink();
        }
        user.activateWithPassword(passwordEncoder.encode(request.password()));
        audit.recordByUser(AuditAction.PASSWORD_SET, user.getId());
        log.info("User {} set a password through a link", user.getId());
    }

    private boolean isCurrent(long userId, PendingPasswordLink link) {
        return users.findById(userId)
                .filter(user -> accepts(user, link.authenticationVersion()))
                .isPresent();
    }

    // A link ends when the password, role or status of the account changes.
    private boolean accepts(AppUser user, long authenticationVersion) {
        return user.getAuthenticationVersion() == authenticationVersion
                && user.getStatus() != UserStatus.INACTIVE
                && policy.canSetPassword(user);
    }

    private static ApiException invalidLink() {
        return new ApiException(ErrorCode.INVALID_PASSWORD_TOKEN, "The link is invalid or has expired");
    }
}
