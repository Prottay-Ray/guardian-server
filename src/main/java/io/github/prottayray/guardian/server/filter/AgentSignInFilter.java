package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.security.AgentServer;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;

// Everybody can send these requests, so they are counted. Then Spring Security gets what it needs to answer them.
@Slf4j
@RequiredArgsConstructor
public class AgentSignInFilter extends OncePerRequestFilter {

    private final String address;
    private final RateLimitService rateLimits;
    private final ProblemResponseWriter problemWriter;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            rateLimits.check(RateLimitedAction.AGENT_SIGN_IN, RateLimitScope.IP, request.getRemoteAddr());
        } catch (ApiException exception) {
            log.warn("Rejected the sign-in of a coding agent with {}", exception.getCode());
            problemWriter.write(response, exception.getCode(), exception.getMessage());
            return;
        }
        AgentServer.at(address).enter();
        try {
            chain.doFilter(request, response);
        } finally {
            AgentServer.leave();
        }
    }
}
