package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.enums.CredentialType;
import java.time.Instant;

public record CredentialResponse(
        long id,
        CredentialType type,
        CredentialStatus status,
        Instant validFrom,
        Instant expiresAt,
        Instant revokedAt,
        Long createdBy,
        Long revokedBy,
        Instant createdAt) {}
