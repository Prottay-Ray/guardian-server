package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HttpHeader(
        @NotBlank @Size(max = Limits.NAME_LENGTH) String name,
        @NotNull @Size(max = Limits.TRIAL_LINE_LENGTH) String value) {}
