package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.responsedto.CredentialResponse;

public final class CredentialMapper {

    private CredentialMapper() {}

    public static CredentialResponse toResponse(ServiceCredential credential) {
        return new CredentialResponse(
                credential.getId(),
                credential.getType(),
                credential.getStatus(),
                credential.getValidFrom(),
                credential.getExpiresAt(),
                credential.getRevokedAt(),
                credential.getCreatedBy(),
                credential.getRevokedBy(),
                credential.getCreatedAt());
    }
}
