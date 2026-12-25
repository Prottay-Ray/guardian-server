package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;

// What the application answers.
public record TrialAnswer(
        @Min(OK) @Max(HIGHEST_STATUS) Integer status,
        @Size(max = Limits.TRIAL_HEADERS) List<@NotNull @Valid HttpHeader> headers,
        @Size(max = Limits.TRIAL_BODY_LENGTH) String body) {

    static final int OK = 200;
    static final int HIGHEST_STATUS = 599;

    public TrialAnswer {
        status = Objects.requireNonNullElse(status, OK);
        headers = Objects.requireNonNullElse(headers, List.of());
        body = Objects.requireNonNullElse(body, "");
    }

    @Override
    public String toString() {
        return "TrialAnswer[hidden]";
    }
}
