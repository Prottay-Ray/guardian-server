package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.service.MeterService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/*
 * An SDK waits 5 seconds for an answer and then asks again. When more instances start at once than the server can
 * answer in this time, it would only work for those that gave up, and nobody would ever get an answer. So a request
 * that waited too long is refused at once, which costs nearly nothing, and the others are answered in time.
 */
@Slf4j
@Component
@Order(OverloadFilter.ORDER)
@RequiredArgsConstructor
public class OverloadFilter extends OncePerRequestFilter {

    // Inside of the request log and the metrics, which then see the answer.
    static final int ORDER = OutageFilter.ORDER - 1;

    private static final long LONGEST_WAIT_NANOS = Duration.ofSeconds(2).toNanos();

    private final ProblemResponseWriter problemWriter;
    private final MeterService meters;
    private final ThreadLocal<Long> waited = new ThreadLocal<>();

    // For the threads of the server: remembers how long the request had to wait for one.
    public Runnable timed(Runnable work) {
        long arrivedAt = System.nanoTime();
        return () -> {
            waited.set(System.nanoTime() - arrivedAt);
            try {
                work.run();
            } finally {
                waited.remove();
            }
        };
    }

    // People who use the console wait longer than an SDK, and get their answer.
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(ApiPaths.SDK);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Long nanos = waited.get();
        // The next request of the same connection did not wait.
        waited.remove();
        if (nanos == null || nanos <= LONGEST_WAIT_NANOS) {
            chain.doFilter(request, response);
            return;
        }
        meters.countOverload();
        log.debug("Refused a request that waited {} ms", Duration.ofNanos(nanos).toMillis());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Limits.BUSY_RETRY_SECONDS));
        problemWriter.write(response, ErrorCode.SERVER_BUSY, "Too many requests are waiting. Try again in a moment");
    }
}
