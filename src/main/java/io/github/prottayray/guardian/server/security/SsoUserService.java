package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.SsoProblem;
import io.github.prottayray.guardian.server.exception.SsoException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SsoAttempt;
import io.github.prottayray.guardian.server.model.SsoIdentity;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.service.SsoSignInService;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

// This happens before Spring Security stores anything in the session.
@Slf4j
@Component
@ConditionalOnBooleanProperty("guardian.sso.enabled")
public class SsoUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    // The clock of the provider can be behind.
    private static final Duration CLOCK_DIFFERENCE = Duration.ofMinutes(1);

    private final OidcUserService claims = new OidcUserService();
    private final SsoSignInService signIns;
    private final SsoProperties sso;

    public SsoUserService(SsoSignInService signIns, SsoProperties sso) {
        this.signIns = signIns;
        this.sso = sso;
        claims.setOauth2UserService(SsoRequests::describePerson);
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) {
        try {
            OidcUser user = claims.loadUser(request);
            SsoAttempt attempt = attempt();
            return new SsoUser(user, signIn(user, attempt), attempt);
        } catch (RestClientException exception) {
            throw refusal(SsoProblem.PROVIDER_FAILED, exception);
        } catch (SsoException exception) {
            throw refusal(exception.getProblem(), exception);
        }
    }

    private static OAuth2AuthenticationException refusal(SsoProblem problem, Exception cause) {
        return new OAuth2AuthenticationException(new OAuth2Error(problem.name()), cause);
    }

    private Caller signIn(OidcUser user, SsoAttempt attempt) {
        Long confirmedUserId = null;
        if (attempt.isConfirmation()) {
            requireFresh(user.getIdToken().getAuthenticatedAt(), attempt.startedAt());
            confirmedUserId = Caller.current().map(Caller::userId).orElse(null);
        }
        return signIns.signIn(toIdentity(user), confirmedUserId);
    }

    private static SsoAttempt attempt() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            SsoAttempt attempt = SsoAttempts.current(attributes.getRequest());
            if (attempt != null) {
                return attempt;
            }
        }
        throw new SsoException(SsoProblem.PROVIDER_FAILED);
    }

    // Without the time, the provider might not have asked for anything.
    private static void requireFresh(@Nullable Instant authenticatedAt, Instant startedAt) {
        if (authenticatedAt == null || authenticatedAt.isBefore(startedAt.minus(CLOCK_DIFFERENCE))) {
            log.warn("The identity provider did not say that somebody just signed in");
            throw new SsoException(SsoProblem.NOT_CONFIRMED);
        }
    }

    private SsoIdentity toIdentity(OidcUser user) {
        return new SsoIdentity(
                sso.issuer(),
                SsoUser.subjectOf(user),
                user.getEmail(),
                Boolean.TRUE.equals(user.getEmailVerified()),
                user.getFullName(),
                groupsOf(user));
    }

    private Set<String> groupsOf(OidcUser user) {
        Object groups = user.getClaims().get(sso.groupsClaim());
        if (groups instanceof Collection<?> several) {
            return several.stream().map(String::valueOf).collect(Collectors.toSet());
        }
        if (groups == null && sso.managesRoles()) {
            log.warn(
                    "The identity provider did not send the claim {}, so nobody becomes an administrator",
                    sso.groupsClaim());
        }
        return groups == null ? Set.of() : Set.of(groups.toString());
    }
}
