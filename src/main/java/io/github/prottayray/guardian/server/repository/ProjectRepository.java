package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.model.ProjectStatistics;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    @Query("""
            select p from Project p
            where :admin = true
              or exists (select 1 from ProjectMember m where m.projectId = p.id and m.userId = :userId)
            order by lower(p.name), p.id
            """)
    List<Project> findVisible(long userId, boolean admin);

    // Activity is a change to the project, to one of its flows or versions, or to a setting.
    @Query("""
            select p.id,
              (select count(f) from Flow f where f.projectId = p.id),
              (select count(a) from ProjectServiceAssignment a where a.projectId = p.id),
              (select count(m) from ProjectMember m where m.projectId = p.id),
              greatest(
                p.modifiedAt,
                coalesce((select max(f.modifiedAt) from Flow f where f.projectId = p.id), p.modifiedAt),
                coalesce((
                  select max(v.modifiedAt) from FlowVersion v join Flow f on f.id = v.flowId
                  where f.projectId = p.id), p.modifiedAt),
                coalesce((
                  select max(c.publishedAt) from FlowPublication c join Flow f on f.id = c.flowId
                  where f.projectId = p.id), p.modifiedAt))
            from Project p where p.id in :ids
            """)
    List<ProjectStatistics> findStatistics(Collection<Long> ids);

    List<Project> findAllByIdInOrderByNameAscIdAsc(Collection<Long> ids);

    Optional<Project> findByNameIgnoreCase(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findByIdForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findByIdForShare(long id);
}
