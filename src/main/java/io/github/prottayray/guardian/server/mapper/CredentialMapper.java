package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.CredentialResponse;

public final class CredentialMapper {

    private CredentialMapper() {}

    public static CredentialResponse toResponse(ServiceCredential credential, ActorNames names) {
        return new CredentialResponse(
                credential.getId(),
                credential.getEnvironmentId(),
                credential.getType(),
                credential.getStatus(),
                credential.getValidFrom(),
                credential.getExpiresAt(),
                credential.getRevokedAt(),
                credential.getCreatedBy(),
                names.of(credential.getCreatedBy()),
                credential.getRevokedBy(),
                names.of(credential.getRevokedBy()),
                credential.getCreatedAt());
    }
}
