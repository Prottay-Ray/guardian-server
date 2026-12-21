package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Texts;
import java.util.Objects;

// A null repeatMax means unlimited, as in the database.
public record ValidatorSpec(
        Long delayMinMs,
        Long delayMaxMs,
        Integer repeatMin,
        Integer repeatMax,
        String requestValidator,
        String responseValidator) {

    public static final ValidatorSpec DEFAULT = new ValidatorSpec(0L, null, 1, 1, null, null);

    public ValidatorSpec {
        delayMinMs = Objects.requireNonNullElse(delayMinMs, 0L);
        repeatMin = Objects.requireNonNullElse(repeatMin, 1);
        requestValidator = Texts.blankToNull(requestValidator);
        responseValidator = Texts.blankToNull(responseValidator);
    }

    public boolean allowsRepetition() {
        return repeatMax == null || repeatMax > 1;
    }
}
