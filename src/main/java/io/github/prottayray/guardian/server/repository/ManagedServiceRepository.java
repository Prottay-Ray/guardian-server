package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ManagedServiceRepository extends JpaRepository<ManagedService, Long> {

    boolean existsByName(String name);

    Optional<ManagedService> findByName(String name);

    List<ManagedService> findByIdGreaterThanOrderByIdAsc(long id, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ManagedService s where s.id = :id")
    Optional<ManagedService> findByIdForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from ManagedService s where s.id in :ids order by s.id")
    List<ManagedService> findAllByIdForShare(Collection<Long> ids);

    @Query("""
            select count(s) > 0
            from Stage s join Flow f on f.publishedVersionId = s.flowVersionId
            where s.serviceId = :serviceId and f.status = :flowStatus
            """)
    boolean isUsedByPublishedFlow(long serviceId, EntityStatus flowStatus);
}
