package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// The variables are dynamic maps, so CEL's own type checker would accept request.metod.
final class UnknownFieldDetector {

    private static final Set<String> KNOWN_FIELDS = Set.of(
            CelVariables.REQUEST_METHOD,
            CelVariables.REQUEST_PATH,
            CelVariables.REQUEST_SEGMENTS,
            CelVariables.REQUEST_HEADERS,
            "request.query",
            "request.body",
            "response.statusCode",
            CelVariables.RESPONSE_HEADERS,
            "response.body");

    private UnknownFieldDetector() {}

    static List<String> detect(Set<String> references) {
        return references.stream()
                .filter(UnknownFieldDetector::belongsToRequestOrResponse)
                .filter(reference -> !KNOWN_FIELDS.contains(reference))
                .map(reference -> "Unknown field " + reference + ". Use one of " + fieldsLike(reference))
                .toList();
    }

    private static String fieldsLike(String reference) {
        String variable = reference.substring(0, reference.indexOf('.') + 1);
        return KNOWN_FIELDS.stream()
                .filter(field -> field.startsWith(variable))
                .sorted()
                .collect(Collectors.joining(", "));
    }

    private static boolean belongsToRequestOrResponse(String reference) {
        return reference.startsWith(CelVariables.REQUEST + ".") || reference.startsWith(CelVariables.RESPONSE + ".");
    }
}
