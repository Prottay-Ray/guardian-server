package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import org.jspecify.annotations.Nullable;

// A service for a coding agent, whose person may only see one flow of the project. So it does not say who assigned it.
public record AgentServiceResponse(
        long serviceId, String name, @Nullable String description, EntityStatus status) {}
