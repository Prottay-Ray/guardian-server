package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.service.SessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@RequiredArgsConstructor
public class SessionValidationFilter extends OncePerRequestFilter {

    private final SessionService sessionService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        SessionIdentity.current()
                .filter(identity -> !sessionService.isValid(identity, request.getSession(false)))
                .ifPresent(identity -> {
                    log.info("Ending outdated session of user {}", identity.userId());
                    sessionService.end(request.getSession(false));
                    SecurityContextHolder.clearContext();
                });
        chain.doFilter(request, response);
    }
}
