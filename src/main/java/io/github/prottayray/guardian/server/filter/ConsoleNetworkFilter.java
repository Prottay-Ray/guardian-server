package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.NetworkRange;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

// Only the configuration of the deployment decides who gets here, so nobody can lock everyone out in the console.
@Slf4j
@RequiredArgsConstructor
public class ConsoleNetworkFilter extends OncePerRequestFilter {

    // Probes come from the platform that runs Guardian, not from the people who use it.
    private static final RequestMatcher HEALTH =
            PathPatternRequestMatcher.withDefaults().matcher(ApiPaths.HEALTH_PATTERN);

    private final List<NetworkRange> networks;
    private final ProblemResponseWriter problemWriter;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return HEALTH.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (NetworkRange.allows(networks, request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        log.warn("Rejected request from {}, which is not in a console network", request.getRemoteAddr());
        problemWriter.write(response, ErrorCode.NETWORK_NOT_ALLOWED, "Guardian cannot be used from this network");
    }
}
