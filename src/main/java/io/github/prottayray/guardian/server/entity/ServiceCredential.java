package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.enums.CredentialType;
import io.github.prottayray.guardian.server.model.StoredSecret;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class ServiceCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long serviceId;

    private Long environmentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private CredentialType type;

    private String secretReference;
    private String secretCiphertext;
    private String secretHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private CredentialStatus status;

    private Instant validFrom;
    private Instant expiresAt;
    private Instant revokedAt;

    @CreatedBy
    private Long createdBy;

    private Long revokedBy;
    private Instant createdAt;

    public static ServiceCredential hmac(long serviceId, long environmentId, StoredSecret secret, Instant now) {
        ServiceCredential credential = new ServiceCredential();
        credential.serviceId = serviceId;
        credential.environmentId = environmentId;
        credential.type = CredentialType.HMAC;
        credential.secretReference = secret.reference();
        credential.secretCiphertext = secret.ciphertext();
        credential.status = CredentialStatus.ACTIVE;
        credential.validFrom = now;
        credential.createdAt = now;
        return credential;
    }

    public boolean isRevoked() {
        return status == CredentialStatus.REVOKED;
    }

    public boolean isUsableAt(Instant now) {
        return !isRevoked() && !now.isBefore(validFrom) && (expiresAt == null || now.isBefore(expiresAt));
    }

    public void retire(Instant expiry) {
        status = CredentialStatus.RETIRING;
        expiresAt = expiry;
    }

    public void revoke(long actorId, Instant now) {
        status = CredentialStatus.REVOKED;
        revokedAt = now;
        revokedBy = actorId;
    }
}
