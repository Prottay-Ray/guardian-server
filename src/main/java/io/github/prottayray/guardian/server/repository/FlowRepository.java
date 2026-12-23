package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.model.FlowReference;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface FlowRepository extends JpaRepository<Flow, Long> {

    List<Flow> findByIdGreaterThanOrderByIdAsc(long id, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Flow f where f.id = :id")
    Optional<Flow> findByIdForUpdate(long id);

    @Query("""
            select f.id, f.name from Flow f
            where f.status = :status
              and exists (
                select 1 from Stage s where s.flowVersionId = f.publishedVersionId and s.serviceId = :serviceId)
            order by f.id
            """)
    Page<FlowReference> findByServiceInPublishedVersion(long serviceId, EntityStatus status, Pageable page);
}
