package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.responsedto.EnvironmentResponse;

public final class EnvironmentMapper {

    private EnvironmentMapper() {}

    public static EnvironmentResponse toResponse(Environment environment) {
        return new EnvironmentResponse(
                environment.getId(),
                environment.getName(),
                environment.getDescription(),
                environment.getType(),
                environment.getStatus(),
                environment.isProtected(),
                environment.getCreatedAt(),
                environment.getModifiedAt());
    }
}
