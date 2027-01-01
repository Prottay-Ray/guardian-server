package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.SsoProblem;
import io.github.prottayray.guardian.server.exception.SsoException;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.client.RestClient;

// Whoever signs in waits for these requests, so they fail soon.
public final class SsoRequests {

    static final Duration TIMEOUT = Duration.ofSeconds(5);

    private static final String SUBJECT = "sub";

    private SsoRequests() {}

    static @Nullable Map<String, Object> describeProvider(String address) {
        return client().build().get().uri(address).retrieve().body(new ParameterizedTypeReference<>() {});
    }

    static OAuth2User describePerson(OAuth2UserRequest request) {
        // Spring Security only asks for a person when the provider has an address for it.
        String address = request.getClientRegistration()
                .getProviderDetails()
                .getUserInfoEndpoint()
                .getUri();
        Map<String, Object> answer = client().build()
                .get()
                .uri(Objects.requireNonNull(address))
                .headers(headers ->
                        headers.setBearerAuth(request.getAccessToken().getTokenValue()))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (answer == null || !(answer.get(SUBJECT) instanceof String)) {
            throw new SsoException(SsoProblem.PROVIDER_FAILED);
        }
        return new DefaultOAuth2User(AuthorityUtils.NO_AUTHORITIES, answer, SUBJECT);
    }

    public static RestClientAuthorizationCodeTokenResponseClient tokens() {
        RestClientAuthorizationCodeTokenResponseClient tokens = new RestClientAuthorizationCodeTokenResponseClient();
        tokens.setRestClient(client().configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .build());
        return tokens;
    }

    private static RestClient.Builder client() {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(TIMEOUT);
        requests.setReadTimeout(TIMEOUT);
        return RestClient.builder().requestFactory(requests);
    }
}
