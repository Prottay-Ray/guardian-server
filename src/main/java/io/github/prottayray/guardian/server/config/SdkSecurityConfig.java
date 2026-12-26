package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.filter.SdkAuthenticationFilter;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.RejectionLogService;
import io.github.prottayray.guardian.server.service.SdkAuthenticationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

@Configuration(proxyBeanMethods = false)
public class SdkSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain sdkSecurity(
            HttpSecurity http,
            SdkAuthenticationService authenticationService,
            ProblemResponseWriter problemWriter,
            MeterService meters,
            RejectionLogService rejections) {
        return http.securityMatcher(ApiPaths.SDK_PATTERN)
                // SDK requests are signed and carry no cookies, so CSRF does not apply.
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .addFilterBefore(
                        new SdkAuthenticationFilter(authenticationService, problemWriter, meters, rejections),
                        AuthorizationFilter.class)
                .build();
    }
}
