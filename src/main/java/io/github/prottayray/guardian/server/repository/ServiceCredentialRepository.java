package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.enums.CredentialType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceCredentialRepository extends JpaRepository<ServiceCredential, Long> {

    List<ServiceCredential> findByServiceIdAndIdLessThanOrderByIdDesc(long serviceId, long id, Limit limit);

    Optional<ServiceCredential> findByServiceIdAndTypeAndStatus(
            long serviceId, CredentialType type, CredentialStatus status);

    Optional<ServiceCredential> findByIdAndServiceId(long id, long serviceId);
}
