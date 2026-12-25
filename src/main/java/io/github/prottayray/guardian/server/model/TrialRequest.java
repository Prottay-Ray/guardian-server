package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;

// A request as a client sends it, so that reading it is tried too.
public record TrialRequest(
        @Schema(example = "POST") @NotNull @Pattern(regexp = "[A-Za-z]{1,20}") String method,

        @Schema(description = "The path, with the query if there is one", example = "/payments?type=card")
        @NotNull @Pattern(regexp = "/[^\\s#]*") @Size(max = Limits.TRIAL_LINE_LENGTH) String target,

        @Size(max = Limits.TRIAL_HEADERS) List<@NotNull @Valid HttpHeader> headers,
        @Size(max = Limits.TRIAL_BODY_LENGTH) String body) {

    public TrialRequest {
        headers = Objects.requireNonNullElse(headers, List.of());
        body = Objects.requireNonNullElse(body, "");
    }

    @Override
    public String toString() {
        return "TrialRequest[hidden]";
    }
}
