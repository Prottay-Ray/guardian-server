package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SsoAttempt;
import java.io.Serial;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

// Never stored, see SsoSuccessHandler.
@Getter
@EqualsAndHashCode(callSuper = true)
class SsoUser extends DefaultOidcUser {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient Caller caller;
    private final transient SsoAttempt attempt;

    SsoUser(OidcUser user, Caller caller, SsoAttempt attempt) {
        super(AuthorityUtils.NO_AUTHORITIES, user.getIdToken(), user.getUserInfo());
        this.caller = caller;
        this.attempt = attempt;
    }

    // Spring Security refuses an ID token without a subject.
    static String subjectOf(OidcUser user) {
        return Objects.requireNonNull(user.getSubject());
    }
}
