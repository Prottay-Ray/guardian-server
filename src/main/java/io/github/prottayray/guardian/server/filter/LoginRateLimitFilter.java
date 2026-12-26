package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.SignInResult;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.security.LoginRequests;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.SignInLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@RequiredArgsConstructor
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private final SignInLimitService limits;
    private final ProblemResponseWriter problemWriter;
    private final MeterService meters;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod()) || !ApiPaths.LOGIN.equals(request.getServletPath());
    }

    // An outage can be the cause of any failure. All of them are rethrown.
    @SuppressWarnings({"checkstyle:IllegalCatch", "PMD.AvoidCatchingGenericException"})
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            limits.check(LoginRequests.account(request), request.getRemoteAddr());
        } catch (ApiException exception) {
            meters.countSignIn(SignInResult.REJECTED);
            log.warn("Rejected login with {}", exception.getCode());
            problemWriter.write(response, exception.getCode(), exception.getMessage());
            return;
        }
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException exception) {
            if (DataFailures.isOutage(exception)) {
                limits.takeBack(LoginRequests.account(request), request.getRemoteAddr());
            }
            throw exception;
        }
    }
}
