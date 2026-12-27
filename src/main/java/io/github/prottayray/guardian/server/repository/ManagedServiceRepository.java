package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ManagedService;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ManagedServiceRepository extends JpaRepository<ManagedService, Long> {

    boolean existsByName(String name);

    Optional<ManagedService> findByName(String name);

    @Query("""
            select s from ManagedService s
            where s.id > :id
              and (:everywhere = true or exists (
                select 1 from ProjectServiceAssignment a where a.projectId in :projectIds and a.serviceId = s.id))
            order by s.id
            """)
    List<ManagedService> findPage(boolean everywhere, Collection<Long> projectIds, long id, Limit limit);

    @Query("""
            select s from ManagedService s
            where s.id in (select a.serviceId from ProjectServiceAssignment a where a.projectId = :projectId)
            order by s.name
            """)
    List<ManagedService> findByProject(long projectId);

    @Query("""
            select count(s) > 0 from ManagedService s
            where s.id = :id
              and (:everywhere = true or exists (
                select 1 from ProjectServiceAssignment a where a.projectId in :projectIds and a.serviceId = s.id))
            """)
    boolean existsVisible(long id, boolean everywhere, Collection<Long> projectIds);

    @Query("""
            select s.id from ManagedService s
            where s.id in :ids
              and (:everywhere = true or exists (
                select 1 from ProjectServiceAssignment a where a.projectId in :projectIds and a.serviceId = s.id))
            """)
    Set<Long> findVisibleIds(Collection<Long> ids, boolean everywhere, Collection<Long> projectIds);

    // The services that a flow uses wherever it is switched on, but that a project may not use.
    @Query("""
            select s.name from ManagedService s
            where exists (
                select 1 from FlowSetting setting join setting.audiences audience
                  join Stage t on t.flowVersionId = setting.flowVersionId
                    or (setting.start.startedAt is null and t.flowVersionId = audience.previousVersionId)
                where setting.flowId = :flowId and setting.enabled and t.serviceId = s.id)
              and not exists (
                select 1 from ProjectServiceAssignment a where a.projectId = :projectId and a.serviceId = s.id)
            order by s.name
            """)
    List<String> findNamesInUseOutsideProject(long flowId, long projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ManagedService s where s.id = :id")
    Optional<ManagedService> findByIdForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from ManagedService s where s.id in :ids order by s.id")
    List<ManagedService> findAllByIdForShare(Collection<Long> ids);

    @Query("""
            select service from ManagedService service
            where service.id in (select stage.serviceId from Stage stage where stage.flowVersionId = :versionId)
            order by service.id
            """)
    List<ManagedService> findByVersion(long versionId);
}
