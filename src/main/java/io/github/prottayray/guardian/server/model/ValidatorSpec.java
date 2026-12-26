package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ValidatorSpec(
        Long delayMinMs,
        @Nullable Long delayMaxMs,
        Integer repeatMin,

        @Schema(
                description = "How often the stage can happen in a run. Null means any number of times when the "
                        + "stage has a connector to itself, and otherwise once")
        @Nullable Integer repeatMax,

        @Nullable String requestValidator,
        @Nullable String responseValidator) {

    public static final ValidatorSpec DEFAULT = new ValidatorSpec(0L, null, 1, 1, null, null);

    public ValidatorSpec {
        delayMinMs = Objects.requireNonNullElse(delayMinMs, 0L);
        repeatMin = Objects.requireNonNullElse(repeatMin, 1);
        requestValidator = Texts.blankToNull(requestValidator);
        responseValidator = Texts.blankToNull(responseValidator);
    }

    // For services that never receive a request of the stage.
    public ValidatorSpec withoutExpressions() {
        return new ValidatorSpec(delayMinMs, delayMaxMs, repeatMin, repeatMax, null, null);
    }

    // A repeatMin above 1 says that the stage is meant to repeat, so a missing connector is a mistake then.
    ValidatorSpec withoutRepetition() {
        return repeatMax == null && repeatMin == 1
                ? new ValidatorSpec(delayMinMs, delayMaxMs, repeatMin, 1, requestValidator, responseValidator)
                : this;
    }

    public boolean allowsRepetition() {
        return repeatMax == null || repeatMax > 1;
    }
}
