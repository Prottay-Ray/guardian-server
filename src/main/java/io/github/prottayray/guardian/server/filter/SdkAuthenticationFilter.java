package io.github.prottayray.guardian.server.filter;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.SdkAuthenticationException;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.security.CachedBodyRequest;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.security.SignedRequestParser;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.SdkAuthenticationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@RequiredArgsConstructor
public class SdkAuthenticationFilter extends OncePerRequestFilter {

    private final SdkAuthenticationService authenticationService;
    private final ProblemResponseWriter problemWriter;
    private final MeterService meters;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        byte[] body = request.getInputStream().readNBytes(Limits.SDK_BODY_BYTES + 1);
        if (body.length > Limits.SDK_BODY_BYTES) {
            log.warn("Rejected SDK request with a body over {} bytes", Limits.SDK_BODY_BYTES);
            problemWriter.write(response, ErrorCode.INVALID_REQUEST, "The request body is too large");
            return;
        }
        try {
            authenticate(request, body);
        } catch (SdkAuthenticationException exception) {
            meters.countSdkRejection(exception.getRejection());
            log.warn("Rejected SDK request: {}", exception.getReason());
            problemWriter.write(response, exception.getCode(), exception.getMessage());
            return;
        } catch (DataAccessException | TransactionException exception) {
            log.error("SDK authentication is unavailable", exception);
            problemWriter.write(
                    response, ErrorCode.DEPENDENCY_UNAVAILABLE, "SDK authentication is temporarily unavailable");
            return;
        }
        chain.doFilter(new CachedBodyRequest(request, body), response);
    }

    private void authenticate(HttpServletRequest request, byte[] body) {
        SdkIdentity identity = authenticationService.authenticate(
                SignedRequestParser.parse(request, body),
                SignedRequestParser.signature(request),
                request.getRemoteAddr());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new PreAuthenticatedAuthenticationToken(identity, null, List.of()));
        SecurityContextHolder.setContext(context);
    }
}
