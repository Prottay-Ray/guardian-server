package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import org.jspecify.annotations.Nullable;

// The person may only see one flow of the project, so this does not say who assigned the service.
public record AgentServiceResponse(
        long serviceId, String name, @Nullable String description, EntityStatus status) {}
