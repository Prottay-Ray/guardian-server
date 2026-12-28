package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.enums.BodyProblem;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.HttpHeader;
import io.github.prottayray.guardian.server.model.SeenRequest;
import io.github.prottayray.guardian.server.model.SeenResponse;
import io.github.prottayray.guardian.server.model.TrialAnswer;
import io.github.prottayray.guardian.server.model.TrialRequest;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;

// Reads requests and answers as the SDK does, so that an expression sees the same values.
final class RequestReader {

    private static final String BODY = "body";
    private static final String HEADERS = "headers";
    private static final String SEPARATOR = "/";

    private RequestReader() {}

    static SeenRequest read(TrialRequest request) {
        try {
            return decode(request);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST,
                    "The path, the query or the form of a request has a % that is not followed by two hexadecimal digits, "
                            + "such as %20 for a space",
                    exception);
        }
    }

    private static SeenRequest decode(TrialRequest request) {
        String[] target = request.target().split("\\?", 2);
        String method = request.method().toUpperCase(Locale.ROOT);
        Map<String, String> headers = read(request.headers());
        MediaType type = BodyReader.typeOf(headers);
        Map<String, String> parameters =
                ParameterReader.read(method, target.length == 1 ? "" : target[1], type, request.body());
        BodyReader body =
                ParameterReader.isForm(type) ? new BodyReader(parameters, null) : BodyReader.read(request.body(), type);
        return new SeenRequest(
                // Spring answers HEAD with the handler for GET.
                "HEAD".equals(method) ? "GET" : method,
                pathOf(target[0]),
                headers,
                parameters,
                body.value(),
                body.problem());
    }

    static SeenResponse read(TrialAnswer response) {
        Map<String, String> headers = read(response.headers());
        BodyReader body = BodyReader.read(response.body(), BodyReader.typeOf(headers));
        return new SeenResponse(response.status(), headers, body.value(), body.problem());
    }

    static Map<String, Object> variableOf(SeenRequest request) {
        Map<String, Object> values = new HashMap<>();
        values.put("method", request.method());
        values.put("path", request.path() == null ? ValueView.UNREADABLE : request.path());
        values.put("segments", request.path() == null ? ValueView.UNREADABLE : segmentsOf(request.path()));
        values.put(HEADERS, request.headers());
        values.put("query", request.query());
        values.put(BODY, valueOf(request.body(), request.bodyProblem()));
        return Map.of(CelVariables.REQUEST, values);
    }

    static Map<String, Object> variableOf(SeenResponse response) {
        Map<String, Object> values = new HashMap<>();
        values.put("statusCode", (long) response.statusCode());
        values.put(HEADERS, response.headers());
        values.put(BODY, valueOf(response.body(), response.bodyProblem()));
        return Map.of(CelVariables.RESPONSE, values);
    }

    private static @Nullable Object valueOf(@Nullable Object body, @Nullable BodyProblem problem) {
        return problem == null ? body : ValueView.UNREADABLE;
    }

    private static Map<String, String> read(List<HttpHeader> headers) {
        Map<String, String> values = new LinkedHashMap<>();
        headers.forEach(header -> values.merge(
                header.name().toLowerCase(Locale.ROOT), header.value(), (first, second) -> first + ", " + second));
        return values;
    }

    // An encoded slash is still encoded here, so it does not separate two segments.
    private static List<String> segmentsOf(String path) {
        return SEPARATOR.equals(path) ? List.of() : List.of(path.substring(1).split(SEPARATOR));
    }

    /*
     * Repeated slashes count as one. Null for a path with . or .., because a server follows them and Spring does not,
     * so nobody knows which handler comes.
     */
    private static @Nullable String pathOf(String encoded) {
        List<String> names = RequestPath.parse(encoded, null).pathWithinApplication().elements().stream()
                .filter(PathContainer.PathSegment.class::isInstance)
                .map(segment -> ((PathContainer.PathSegment) segment).valueToMatch())
                .filter(name -> !name.isEmpty())
                .toList();
        if (names.contains(".") || names.contains("..")) {
            return null;
        }
        // An encoded slash belongs to the segment and does not separate two of them.
        return names.stream()
                .map(name -> name.replace(SEPARATOR, "%2F"))
                .collect(Collectors.joining(SEPARATOR, SEPARATOR, ""));
    }
}
