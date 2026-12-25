package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.requestdto.ForgotPasswordRequest;
import io.github.prottayray.guardian.server.responsedto.AuthOptionsResponse;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ForgotPasswordService {

    private final EmailService emails;
    private final RateLimitService rateLimits;
    private final SsoProperties sso;
    private final PasswordResetService resets;

    public AuthOptionsResponse options() {
        return new AuthOptionsResponse(emails.isEnabled(), sso.enabled() ? sso.name() : null, sso.managesRoles());
    }

    // The answer never says whether the account exists. The limit counts unknown addresses for the same reason.
    public void request(ForgotPasswordRequest request) {
        if (!emails.isEnabled()) {
            throw new ApiException(ErrorCode.EMAIL_DISABLED, "Email is not set up, so ask an administrator for a link");
        }
        String email = request.email().toLowerCase(Locale.ROOT);
        rateLimits.check(RateLimitedAction.FORGOT_PASSWORD, RateLimitScope.ACCOUNT, email);
        resets.sendLink(email, AuditOrigin.current());
        log.info("Accepted a request for a password link");
    }
}
