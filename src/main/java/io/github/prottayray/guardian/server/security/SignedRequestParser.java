package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.HeaderNames;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.SdkRejection;
import io.github.prottayray.guardian.server.exception.SdkAuthenticationException;
import io.github.prottayray.guardian.server.model.SignedRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class SignedRequestParser {

    private static final Pattern HEADER_VALUE = Pattern.compile("[A-Za-z0-9._:-]{1,128}");
    private static final Pattern AUDIENCE_ID = Pattern.compile(ValidationPatterns.AUDIENCE_ID);
    private static final Pattern NONCE_VALUE = Pattern.compile("[A-Za-z0-9_-]{16,128}");

    private SignedRequestParser() {}

    public static SignedRequest parse(HttpServletRequest request, byte[] body) {
        return new SignedRequest(
                request.getMethod(),
                request.getRequestURI(),
                request.getQueryString(),
                body,
                header(request, HeaderNames.SERVICE_NAME, HEADER_VALUE),
                header(request, HeaderNames.CREDENTIAL_ID, HEADER_VALUE),
                header(request, HeaderNames.TIMESTAMP, HEADER_VALUE),
                header(request, HeaderNames.NONCE, NONCE_VALUE),
                header(request, HeaderNames.INSTANCE_ID, HEADER_VALUE),
                audienceId(request));
    }

    public static String signature(HttpServletRequest request) {
        return header(request, HeaderNames.SIGNATURE, HEADER_VALUE);
    }

    private static @Nullable String audienceId(HttpServletRequest request) {
        return request.getHeader(HeaderNames.AUDIENCE_ID) == null
                ? null
                : header(request, HeaderNames.AUDIENCE_ID, AUDIENCE_ID);
    }

    private static String header(HttpServletRequest request, String name, Pattern pattern) {
        String value = request.getHeader(name);
        if (value == null || !pattern.matcher(value).matches()) {
            throw new SdkAuthenticationException(SdkRejection.MALFORMED, "missing or malformed " + name);
        }
        return value;
    }
}
