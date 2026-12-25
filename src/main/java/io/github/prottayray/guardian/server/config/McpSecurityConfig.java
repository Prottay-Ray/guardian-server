package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.filter.AgentAuthenticationFilter;
import io.github.prottayray.guardian.server.filter.ConsoleNetworkFilter;
import io.github.prottayray.guardian.server.properties.NetworkProperties;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.AgentAuthenticationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

// The only place where a token of a coding agent works. Everything else needs a session or a signature.
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("guardian.mcp.enabled")
public class McpSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain mcpSecurity(
            HttpSecurity http,
            AgentAuthenticationService authenticationService,
            NetworkProperties networks,
            ProblemResponseWriter problemWriter) {
        return http.securityMatcher(ApiPaths.MCP)
                // Browsers never add a token by themselves, so CSRF does not apply.
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .addFilterBefore(
                        new ConsoleNetworkFilter(networks.consoleNetworks(), problemWriter), AuthorizationFilter.class)
                .addFilterBefore(
                        new AgentAuthenticationFilter(authenticationService, problemWriter), AuthorizationFilter.class)
                .build();
    }
}
