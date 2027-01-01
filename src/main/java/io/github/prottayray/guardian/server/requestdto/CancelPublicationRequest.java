package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record CancelPublicationRequest(
        @NotNull Long revision,
        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String comment) {}
