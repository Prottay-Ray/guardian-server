package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.model.MasterKeyUse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ServiceCredentialRepository extends JpaRepository<ServiceCredential, Long> {

    @Query("""
            select c from ServiceCredential c
            where c.serviceId = :serviceId
              and (:environmentId is null or c.environmentId = :environmentId)
              and c.id < :id
            order by c.id desc
            """)
    List<ServiceCredential> findPage(long serviceId, @Nullable Long environmentId, long id, Limit limit);

    boolean existsByEnvironmentId(long environmentId);

    Optional<ServiceCredential> findByServiceIdAndEnvironmentIdAndStatus(
            long serviceId, long environmentId, CredentialStatus status);

    Optional<ServiceCredential> findByIdAndServiceId(long id, long serviceId);

    // The ID of the key is the second part of a ciphertext. SecretEncryptionService describes the format.
    @Query(nativeQuery = true, value = """
            select split_part(secret_ciphertext, '.', 2) as keyId, count(*) as credentials from service_credential
            where status <> 'REVOKED' and (expires_at is null or expires_at > :now) group by 1
            """)
    List<MasterKeyUse> countUsableByMasterKey(Instant now);

    @Query(nativeQuery = true, value = """
            select distinct on (split_part(secret_ciphertext, '.', 2)) * from service_credential
            where status <> 'REVOKED' and (expires_at is null or expires_at > :now)
            order by split_part(secret_ciphertext, '.', 2), id
            """)
    List<ServiceCredential> findOneUsableForEachMasterKey(Instant now);

    @Query(nativeQuery = true, value = """
            select * from service_credential
            where split_part(secret_ciphertext, '.', 2) <> :keyId or secret_ciphertext like 'v1.%'
            order by id for update
            """)
    List<ServiceCredential> findWithOtherKeyOrOldFormat(String keyId);

    @Modifying
    @Query("update ServiceCredential c set c.secretCiphertext = :ciphertext where c.id = :id")
    void replaceCiphertext(long id, String ciphertext);
}
