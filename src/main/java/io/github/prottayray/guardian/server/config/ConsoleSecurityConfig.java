package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.filter.ConsoleNetworkFilter;
import io.github.prottayray.guardian.server.filter.LoginRateLimitFilter;
import io.github.prottayray.guardian.server.filter.SessionValidationFilter;
import io.github.prottayray.guardian.server.properties.NetworkProperties;
import io.github.prottayray.guardian.server.security.LoginRequests;
import io.github.prottayray.guardian.server.security.LoginSuccessHandler;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.security.SecurityProblemHandler;
import io.github.prottayray.guardian.server.security.SignOutHandler;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.RateLimitService;
import io.github.prottayray.guardian.server.service.SessionService;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@RequiredArgsConstructor
public class ConsoleSecurityConfig {

    private final LoginSuccessHandler loginSuccessHandler;
    private final SignOutHandler signOutHandler;
    private final SecurityProblemHandler problemHandler;
    private final ProblemResponseWriter problemWriter;
    private final RateLimitService rateLimitService;
    private final SessionService sessionService;
    private final NetworkProperties networks;
    private final MeterService meters;

    @Bean
    @Order(2)
    SecurityFilterChain consoleSecurity(HttpSecurity http) {
        return http.csrf(CsrfConfigurer::spa)
                .requestCache(RequestCacheConfigurer::disable)
                .formLogin(login -> login.loginProcessingUrl(ApiPaths.LOGIN)
                        .usernameParameter(LoginRequests.EMAIL_PARAMETER)
                        .successHandler(loginSuccessHandler)
                        .failureHandler(problemHandler))
                .logout(logout -> logout.logoutUrl(ApiPaths.LOGOUT).logoutSuccessHandler(signOutHandler))
                .exceptionHandling(errors ->
                        errors.authenticationEntryPoint(problemHandler).accessDeniedHandler(problemHandler))
                .authorizeHttpRequests(requests -> requests.dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(
                                ApiPaths.CSRF,
                                ApiPaths.AUTH_OPTIONS,
                                ApiPaths.FORGOT_PASSWORD,
                                ApiPaths.SET_PASSWORD,
                                ApiPaths.SET_PASSWORD_CHECK,
                                ApiPaths.SSO_LOGOUT,
                                ApiPaths.HEALTH_PATTERN)
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .addFilterBefore(new ConsoleNetworkFilter(networks.consoleNetworks(), problemWriter), CsrfFilter.class)
                .addFilterBefore(
                        new LoginRateLimitFilter(rateLimitService, problemWriter, meters),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new SessionValidationFilter(sessionService), AuthorizationFilter.class)
                .build();
    }
}
