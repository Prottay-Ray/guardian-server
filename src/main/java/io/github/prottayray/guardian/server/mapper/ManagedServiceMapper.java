package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.responsedto.ManagedServiceResponse;

public final class ManagedServiceMapper {

    private ManagedServiceMapper() {}

    public static ManagedServiceResponse toResponse(ManagedService service) {
        return new ManagedServiceResponse(
                service.getId(),
                service.getName(),
                service.getDescription(),
                service.getStatus(),
                service.getCredentialRotationGracePeriodMs(),
                service.getCreatedAt(),
                service.getModifiedAt());
    }
}
