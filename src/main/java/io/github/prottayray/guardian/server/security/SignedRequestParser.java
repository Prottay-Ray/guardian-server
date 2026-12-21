package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.HeaderNames;
import io.github.prottayray.guardian.server.exception.SdkAuthenticationException;
import io.github.prottayray.guardian.server.model.SignedRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;

public final class SignedRequestParser {

    private static final Pattern HEADER_VALUE = Pattern.compile("[A-Za-z0-9._:-]{1,128}");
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
                header(request, HeaderNames.INSTANCE_ID, HEADER_VALUE));
    }

    public static String signature(HttpServletRequest request) {
        return header(request, HeaderNames.SIGNATURE, HEADER_VALUE);
    }

    private static String header(HttpServletRequest request, String name, Pattern pattern) {
        String value = request.getHeader(name);
        if (value == null || !pattern.matcher(value).matches()) {
            throw new SdkAuthenticationException("missing or malformed " + name);
        }
        return value;
    }
}
