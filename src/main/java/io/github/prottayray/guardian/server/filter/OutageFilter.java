package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.HeaderNames;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/*
 * Answers 503 when PostgreSQL or Redis does not answer, wherever a request needs them: when it signs in, in a
 * controller, or when its session is stored at the end. So it is outside of the filter for sessions.
 */
@Slf4j
@Component
@Order(OutageFilter.ORDER)
@RequiredArgsConstructor
public class OutageFilter extends OncePerRequestFilter {

    // Inside of the request log and the metrics, which then see the answer.
    static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    private final ProblemResponseWriter problemWriter;

    // An outage can be the cause of any failure. All others are rethrown.
    @SuppressWarnings({"checkstyle:IllegalCatch", "PMD.AvoidCatchingGenericException"})
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException exception) {
            if (response.isCommitted() || !DataFailures.isOutage(exception)) {
                throw exception;
            }
            log.error("A required data store is unavailable. {}", DataFailures.describe(exception));
            String requestId = response.getHeader(HeaderNames.REQUEST_ID);
            response.reset();
            response.setHeader(HeaderNames.REQUEST_ID, requestId);
            problemWriter.write(response, ErrorCode.DEPENDENCY_UNAVAILABLE, "A required data store is unavailable");
        }
    }
}
