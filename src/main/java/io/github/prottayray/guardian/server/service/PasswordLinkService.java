package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.PasswordAction;
import io.github.prottayray.guardian.server.enums.RedemptionResult;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.PasswordLink;
import io.github.prottayray.guardian.server.model.PasswordRedemption;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.PasswordTokenRepository;
import io.github.prottayray.guardian.server.requestdto.SetPasswordRequest;
import io.github.prottayray.guardian.server.requestdto.TokenCheckRequest;
import io.github.prottayray.guardian.server.responsedto.TokenCheckResponse;
import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;
import io.github.prottayray.guardian.server.util.SecureRandomDigits;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordLinkService {

    private static final int TOKEN_BYTES = 32;

    private final AppUserRepository users;
    private final PasswordTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties authProperties;
    private final GuardianProperties guardianProperties;
    private final Clock clock;

    // Every new link replaces the previous one of the user.
    public PasswordLink issue(AppUser user) {
        return issue(user, null);
    }

    public PasswordLink issueWithCode(AppUser user) {
        return issue(user, SecureRandomDigits.generate(Limits.PASSWORD_CODE_DIGITS));
    }

    public TokenCheckResponse check(TokenCheckRequest request) {
        boolean usable = tokens.matches(request.userId(), request.token());
        log.debug("Password link of user {} is usable: {}", request.userId(), usable);
        return new TokenCheckResponse(usable, usable && tokens.requiresCode(request.userId()));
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
        AppUser user = users.findByIdForUpdate(request.userId()).orElseThrow(PasswordLinkService::invalidLink);
        if (user.getAuthenticationVersion() != redemption.authenticationVersion()
                || user.getStatus() == UserStatus.INACTIVE) {
            throw invalidLink();
        }
        user.activateWithPassword(passwordEncoder.encode(request.password()));
        log.info("User {} set a password through a link", user.getId());
    }

    private PasswordLink issue(AppUser user, @Nullable String code) {
        PasswordAction action = user.getStatus() == UserStatus.INVITED ? PasswordAction.SETUP : PasswordAction.RESET;
        Duration ttl = action == PasswordAction.SETUP ? authProperties.setupTokenTtl() : authProperties.resetTokenTtl();
        String token = Base64Url.encode(SecureRandomBytes.generate(TOKEN_BYTES));
        tokens.replace(user.getId(), token, code, user.getAuthenticationVersion(), ttl);
        log.info("Issued {} link for user {}", action, user.getId());
        return new PasswordLink(
                action, linkFor(user.getId(), token), code, ttl, clock.instant().plus(ttl));
    }

    // The fragment is never sent to a server, so the token stays out of access logs and referrers.
    private String linkFor(long userId, String token) {
        return guardianProperties.consoleUrl() + "/set-password#user=" + userId + "&token=" + token;
    }

    private static ApiException invalidLink() {
        return new ApiException(ErrorCode.INVALID_PASSWORD_TOKEN, "The link is invalid or has expired");
    }
}
