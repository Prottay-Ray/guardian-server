package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.stereotype.Component;
import org.springframework.util.function.SingletonSupplier;

/*
 * Where the identity provider is and what it can do. Guardian asks when somebody first needs it, and again until there
 * is an answer: a provider that is down must not keep Guardian from starting, or the emergency account from signing in.
 */
@Slf4j
@Component
@ConditionalOnBooleanProperty("guardian.sso.enabled")
public class SsoProvider {

    private static final String ID = "guardian";
    private static final String ISSUER_FIELD = "issuer";

    private final SsoProperties sso;
    private final GuardianProperties guardian;
    private final SingletonSupplier<ClientRegistration> discovered = SingletonSupplier.of(this::discover);

    public SsoProvider(SsoProperties sso, GuardianProperties guardian) {
        this.sso = sso;
        this.guardian = guardian;
    }

    public String issuer() {
        return sso.issuer();
    }

    public ClientRegistration registration() {
        return discovered.obtain();
    }

    private ClientRegistration discover() {
        String address = sso.issuer().replaceAll("/$", "") + "/.well-known/openid-configuration";
        Map<String, Object> answer = SsoRequests.describeProvider(address);
        if (answer == null || !sso.issuer().equals(answer.get(ISSUER_FIELD))) {
            throw new IllegalStateException("The provider at GUARDIAN_SSO_ISSUER calls itself something else");
        }
        log.info("Found the identity provider {}", sso.issuer());
        return ClientRegistrations.fromOidcConfiguration(answer)
                .registrationId(ID)
                .clientId(sso.clientId())
                .clientSecret(sso.clientSecret())
                .clientName(sso.name())
                .redirectUri(guardian.consoleUrl() + ApiPaths.SSO_CALLBACK)
                .scope(sso.scopes())
                .clientSettings(ClientRegistration.ClientSettings.builder()
                        .requireProofKey(true)
                        .build())
                .build();
    }
}
