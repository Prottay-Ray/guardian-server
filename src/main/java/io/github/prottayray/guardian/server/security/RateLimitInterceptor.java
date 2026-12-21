package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RateLimitService rateLimitService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method) {
            RateLimited rateLimited = method.getMethodAnnotation(RateLimited.class);
            if (rateLimited != null) {
                rateLimitService.check(rateLimited.action(), rateLimited.scope(), subject(rateLimited, request));
            }
        }
        return true;
    }

    private static String subject(RateLimited rateLimited, HttpServletRequest request) {
        if (rateLimited.scope() == RateLimitScope.IP) {
            return request.getRemoteAddr();
        }
        return SessionIdentity.current()
                .map(identity -> Long.toString(identity.userId()))
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "Sign in to continue"));
    }
}
