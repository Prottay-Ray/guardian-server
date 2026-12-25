package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.model.Caller;
import java.io.Serial;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

// The account of somebody whom the provider signed in. It is never stored, see SsoSuccessHandler.
@Getter
@EqualsAndHashCode(callSuper = true)
class SsoUser extends DefaultOidcUser {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient Caller caller;

    SsoUser(OidcUser user, Caller caller) {
        super(AuthorityUtils.NO_AUTHORITIES, user.getIdToken(), user.getUserInfo());
        this.caller = caller;
    }
}
