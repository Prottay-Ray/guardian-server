package io.github.prottayray.guardian.server.requestdto;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

public record ConnectServiceRequest(
        @NotNull Long projectId, @Nullable Long serviceId) {}
