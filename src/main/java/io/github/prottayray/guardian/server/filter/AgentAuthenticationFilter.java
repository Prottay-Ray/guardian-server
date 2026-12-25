package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.AgentAuthenticationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@RequiredArgsConstructor
public class AgentAuthenticationFilter extends OncePerRequestFilter {

    private static final String SCHEME = "Bearer";
    private static final String PREFIX = SCHEME + " ";

    private final AgentAuthenticationService authenticationService;
    private final ProblemResponseWriter problemWriter;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            requireNoWebPage(request);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new PreAuthenticatedAuthenticationToken(authenticate(request), null, List.of()));
            SecurityContextHolder.setContext(context);
        } catch (ApiException exception) {
            log.warn("Rejected agent request with {}", exception.getCode());
            if (exception.getCode() == ErrorCode.UNAUTHENTICATED) {
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, SCHEME);
            }
            problemWriter.write(response, exception.getCode(), exception.getMessage());
            return;
        } catch (DataAccessException | TransactionException exception) {
            log.error("Agent authentication is unavailable", exception);
            problemWriter.write(response, ErrorCode.DEPENDENCY_UNAVAILABLE, "Guardian is temporarily unavailable");
            return;
        }
        chain.doFilter(request, response);
    }

    // The protocol asks for this check. Without it, a web page could talk to a server in the network of its visitor.
    private static void requireNoWebPage(HttpServletRequest request) {
        if (request.getHeader(HttpHeaders.ORIGIN) != null) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Web pages cannot use this address");
        }
    }

    private Caller authenticate(HttpServletRequest request) {
        return Optional.ofNullable(request.getHeader(HttpHeaders.AUTHORIZATION))
                .filter(header -> header.regionMatches(true, 0, PREFIX, 0, PREFIX.length()))
                .map(header -> header.substring(PREFIX.length()).strip())
                .flatMap(secret -> authenticationService.authenticate(secret, request.getRemoteAddr()))
                .orElseThrow(() -> new ApiException(
                        ErrorCode.UNAUTHENTICATED,
                        "The agent token is missing, expired or revoked. Create a new one in the console"));
    }
}
