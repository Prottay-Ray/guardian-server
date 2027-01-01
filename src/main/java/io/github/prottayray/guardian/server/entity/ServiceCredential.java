package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.CredentialStatus;
import jakarta.persistence.Column;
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
import org.jspecify.annotations.Nullable;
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

    // Only MasterKeyService replaces it. Otherwise another change at the same time could bring the earlier one back.
    @Column(updatable = false)
    private String secretCiphertext;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private CredentialStatus status;

    private @Nullable Instant expiresAt;
    private @Nullable Instant revokedAt;

    @CreatedBy
    private @Nullable Long createdBy;

    private @Nullable Long revokedBy;
    private Instant createdAt;

    public static ServiceCredential issue(long serviceId, long environmentId, String secretCiphertext, Instant now) {
        ServiceCredential credential = new ServiceCredential();
        credential.serviceId = serviceId;
        credential.environmentId = environmentId;
        credential.secretCiphertext = secretCiphertext;
        credential.status = CredentialStatus.ACTIVE;
        credential.createdAt = now;
        return credential;
    }

    public boolean isRevoked() {
        return status == CredentialStatus.REVOKED;
    }

    public boolean isUsableAt(Instant now) {
        return !isRevoked() && (expiresAt == null || now.isBefore(expiresAt));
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
