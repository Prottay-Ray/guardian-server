package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record CreateProjectRequest(
        @NotBlank @Size(max = Limits.NAME_LENGTH) String name,
        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description) {}
