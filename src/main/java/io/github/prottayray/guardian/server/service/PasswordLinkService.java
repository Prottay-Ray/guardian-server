package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.PasswordAction;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.model.PasswordLink;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.PasswordTokenRepository;
import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;
import io.github.prottayray.guardian.server.util.SecureRandomDigits;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordLinkService {

    private static final int TOKEN_BYTES = 32;

    private final AppUserRepository users;
    private final PasswordTokenRepository tokens;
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

    /*
     * Anyone who knows the address can ask for this link, so it leaves the others alone and never lasts longer than the
     * console says.
     */
    public PasswordLink issueOnRequest(AppUser user) {
        PasswordLink link = create(user, newCode(), authProperties.resetTokenTtl());
        tokens.add(user.getId(), link.token(), link.code(), user.getAuthenticationVersion(), link.validity());
        return link;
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
}
