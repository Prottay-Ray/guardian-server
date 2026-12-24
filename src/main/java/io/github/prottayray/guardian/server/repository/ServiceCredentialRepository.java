package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.enums.CredentialType;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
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

    Optional<ServiceCredential> findByServiceIdAndEnvironmentIdAndTypeAndStatus(
            long serviceId, long environmentId, CredentialType type, CredentialStatus status);

    Optional<ServiceCredential> findByIdAndServiceId(long id, long serviceId);
}
