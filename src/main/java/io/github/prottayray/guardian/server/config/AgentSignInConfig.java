package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.filter.AgentMetadataFilter;
import io.github.prottayray.guardian.server.filter.AgentRegistrationFilter;
import io.github.prottayray.guardian.server.filter.AgentSignInFilter;
import io.github.prottayray.guardian.server.filter.ConsoleNetworkFilter;
import io.github.prottayray.guardian.server.model.AgentAddresses;
import io.github.prottayray.guardian.server.properties.NetworkProperties;
import io.github.prottayray.guardian.server.security.AgentSignInFilters;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.AgentClientService;
import io.github.prottayray.guardian.server.service.RateLimitService;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.databind.json.JsonMapper;

/*
 * The addresses with which a program gets a token when its person agrees in the browser. Nobody is signed in here: the
 * person agrees at AgentConnectionController, with their session.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("guardian.mcp.enabled")
public class AgentSignInConfig {

    @Bean
    @Order(1)
    SecurityFilterChain agentSignInSecurity(
            HttpSecurity http,
            NetworkProperties networks,
            ProblemResponseWriter problemWriter,
            AgentSignInFilters signIn,
            OwnFilters own) {
        http.securityMatcher(addresses())
                // No request here uses a cookie.
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.anyRequest().denyAll())
                .addFilterBefore(
                        new ConsoleNetworkFilter(networks.consoleNetworks(), problemWriter), AuthorizationFilter.class);
        Stream.concat(own.filters().stream(), signIn.create().stream())
                .forEach(filter -> http.addFilterBefore(filter, AuthorizationFilter.class));
        return http.build();
    }

    @Bean
    OwnFilters ownAgentFilters(
            AgentAddresses addresses,
            AgentClientService clients,
            RateLimitService rateLimits,
            ProblemResponseWriter problemWriter,
            JsonMapper jsonMapper) {
        return new OwnFilters(List.of(
                new AgentMetadataFilter(addresses, clients.readsDescriptions(), jsonMapper),
                new AgentSignInFilter(addresses.server(), rateLimits, problemWriter),
                new AgentRegistrationFilter(clients, jsonMapper)));
    }

    // Not beans themselves, because Spring Boot would then use them for every request.
    record OwnFilters(List<Filter> filters) {}

    private static RequestMatcher addresses() {
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        return new OrRequestMatcher(
                paths.matcher(HttpMethod.GET, ApiPaths.PROTECTED_RESOURCE + "/**"),
                paths.matcher(HttpMethod.GET, ApiPaths.AUTHORIZATION_SERVER + "/**"),
                paths.matcher(HttpMethod.GET, ApiPaths.AGENT_AUTHORIZE),
                paths.matcher(HttpMethod.POST, ApiPaths.AGENT_TOKEN),
                paths.matcher(HttpMethod.POST, ApiPaths.AGENT_REVOKE),
                paths.matcher(HttpMethod.POST, ApiPaths.AGENT_REGISTER));
    }
}
