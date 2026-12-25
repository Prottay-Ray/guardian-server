package io.github.prottayray.guardian.server.requestdto;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

// The arguments of the tool connect_service.
public record ConnectServiceRequest(
        @NotNull Long projectId, @Nullable Long serviceId) {}
