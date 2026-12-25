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
import io.github.prottayray.guardian.server.model.PendingPasswordLink;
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
import java.util.Optional;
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

    // A link from an administrator ends all others of the user, for example one that went to the wrong person.
    public PasswordLink issue(AppUser user) {
        return issueInstead(user, null);
    }

    public PasswordLink issueWithCode(AppUser user) {
        return issueInstead(user, newCode());
    }

    // Anyone who knows the address can ask for this link, so it leaves the others alone and never lasts longer than
    // the console says.
    public PasswordLink issueOnRequest(AppUser user) {
        PasswordLink link = create(user, newCode(), authProperties.resetTokenTtl());
        tokens.add(user.getId(), link.token(), link.code(), user.getAuthenticationVersion(), link.validity());
        return link;
    }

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
        AppUser user = users.findByIdForUpdate(request.userId()).orElseThrow(PasswordLinkService::invalidLink);
        if (!accepts(user, redemption.authenticationVersion())) {
            throw invalidLink();
        }
        user.activateWithPassword(passwordEncoder.encode(request.password()));
        log.info("User {} set a password through a link", user.getId());
    }

    private boolean isCurrent(long userId, PendingPasswordLink link) {
        return users.findById(userId)
                .filter(user -> accepts(user, link.authenticationVersion()))
                .isPresent();
    }

    // A link ends when the password, role or status of the account changes.
    private static boolean accepts(AppUser user, long authenticationVersion) {
        return user.getAuthenticationVersion() == authenticationVersion && user.getStatus() != UserStatus.INACTIVE;
    }

    private PasswordLink issueInstead(AppUser user, @Nullable String code) {
        Duration ttl = actionFor(user) == PasswordAction.SETUP
                ? authProperties.setupTokenTtl()
                : authProperties.resetTokenTtl();
        PasswordLink link = create(user, code, ttl);
        tokens.replaceAll(user.getId(), link.token(), code, user.getAuthenticationVersion(), ttl);
        return link;
    }

    private PasswordLink create(AppUser user, @Nullable String code, Duration ttl) {
        PasswordAction action = actionFor(user);
        String token = Base64Url.encode(SecureRandomBytes.generate(TOKEN_BYTES));
        log.info("Issued {} link for user {}", action, user.getId());
        return new PasswordLink(
                action,
                token,
                linkFor(user.getId(), token),
                code,
                ttl,
                clock.instant().plus(ttl));
    }

    private static PasswordAction actionFor(AppUser user) {
        return user.getStatus() == UserStatus.INVITED ? PasswordAction.SETUP : PasswordAction.RESET;
    }

    private static String newCode() {
        return SecureRandomDigits.generate(Limits.PASSWORD_CODE_DIGITS);
    }

    // The fragment is never sent to a server, so the token stays out of access logs and referrers.
    private String linkFor(long userId, String token) {
        return guardianProperties.consoleUrl() + "/set-password#user=" + userId + "&token=" + token;
    }

    private static ApiException invalidLink() {
        return new ApiException(ErrorCode.INVALID_PASSWORD_TOKEN, "The link is invalid or has expired");
    }
}
