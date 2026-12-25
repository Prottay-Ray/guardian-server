package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.CelVariables;
import java.util.List;
import java.util.Set;

// The variables are dynamic maps, so CEL's own type checker would accept request.metod.
final class UnknownFieldDetector {

    private static final Set<String> KNOWN_FIELDS = Set.of(
            CelVariables.REQUEST_METHOD,
            CelVariables.REQUEST_PATH,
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
                .map(reference -> "Unknown field " + reference)
                .toList();
    }

    private static boolean belongsToRequestOrResponse(String reference) {
        return reference.startsWith(CelVariables.REQUEST + ".") || reference.startsWith(CelVariables.RESPONSE + ".");
    }
}
