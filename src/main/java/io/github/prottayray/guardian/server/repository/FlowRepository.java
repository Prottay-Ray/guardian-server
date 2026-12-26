package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.model.FlowReference;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface FlowRepository extends JpaRepository<Flow, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Flow f where f.id = :id")
    Optional<Flow> findByIdForUpdate(long id);

    boolean existsByProjectId(long projectId);

    @Query("""
            select f.id, f.name from Flow f
            where (:projectId is null or f.projectId = :projectId) and exists (
                select 1 from FlowSetting setting join Stage s on s.flowVersionId = setting.flowVersionId
                where setting.flowId = f.id and setting.enabled and s.serviceId = :serviceId)
            order by f.id
            """)
    Page<FlowReference> findPublishedWithService(long serviceId, @Nullable Long projectId, Pageable page);

    @Query("""
            select f.id, f.name from Flow f
            where exists (
                select 1 from FlowSetting setting
                where setting.flowId = f.id and setting.enabled and setting.environmentId = :environmentId)
            order by f.id
            """)
    Page<FlowReference> findPublishedInEnvironment(long environmentId, Pageable page);

    @Query("""
            select f.id, f.name from Flow f
            where exists (
                select 1 from FlowSetting setting join setting.audiences audience
                where setting.flowId = f.id and setting.environmentId = :environmentId and audience.audienceId <> '')
            order by f.id
            """)
    Page<FlowReference> findWithAudiences(long environmentId, Pageable page);
}
