package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.enums.CredentialType;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record CredentialResponse(
        long id,
        long environmentId,
        CredentialType type,
        CredentialStatus status,
        Instant validFrom,
        @Nullable Instant expiresAt,
        @Nullable Instant revokedAt,
        @Nullable Long createdBy,
        @Nullable String createdByName,
        @Nullable Long revokedBy,
        @Nullable String revokedByName,
        Instant createdAt) {}
