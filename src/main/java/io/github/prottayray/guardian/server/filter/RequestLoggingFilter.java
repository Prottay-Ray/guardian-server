package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.HeaderNames;
import io.github.prottayray.guardian.server.constant.LoggingKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    // A filter that writes its own line about a request sets this attribute.
    static final String LOGGED_ELSEWHERE = RequestLoggingFilter.class.getName() + ".LOGGED_ELSEWHERE";

    private static final Pattern VALID_REQUEST_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    // Unexpected failures are only logged with their request ID and rethrown, so every type has to be caught.
    @SuppressWarnings({"checkstyle:IllegalCatch", "PMD.AvoidCatchingGenericException"})
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = resolveRequestId(request);
        response.setHeader(HeaderNames.REQUEST_ID, requestId);
        long startedAt = System.nanoTime();
        MDC.put(LoggingKeys.REQUEST_ID, requestId);
        try {
            chain.doFilter(request, response);
            logCompletion(request, response, startedAt);
        } catch (ServletException | IOException | RuntimeException exception) {
            log.error("{} {} failed", request.getMethod(), request.getRequestURI(), exception);
            throw exception;
        } finally {
            MDC.remove(LoggingKeys.REQUEST_ID);
        }
    }

    // The query string is left out because it can carry cursors and other client data.
    private static void logCompletion(HttpServletRequest request, HttpServletResponse response, long startedAt) {
        // Probes come every few seconds, and only matter when they fail.
        boolean isProbe = request.getRequestURI().startsWith(ApiPaths.ACTUATOR);
        boolean isQuiet = isProbe && response.getStatus() < HttpServletResponse.SC_INTERNAL_SERVER_ERROR
                || request.getAttribute(LOGGED_ELSEWHERE) != null;
        Level level = isQuiet ? Level.DEBUG : Level.INFO;
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        log.atLevel(level)
                .log(
                        "{} {} -> {} in {} ms",
                        request.getMethod(),
                        request.getRequestURI(),
                        response.getStatus(),
                        durationMs);
    }

    // A caller's ID links log lines across systems; anything unusual is replaced to keep the log trustworthy.
    private static String resolveRequestId(HttpServletRequest request) {
        String requestId = request.getHeader(HeaderNames.REQUEST_ID);
        return requestId != null && VALID_REQUEST_ID.matcher(requestId).matches()
                ? requestId
                : UUID.randomUUID().toString();
    }
}
