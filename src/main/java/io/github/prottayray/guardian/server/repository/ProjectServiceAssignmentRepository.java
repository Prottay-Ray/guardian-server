package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ProjectServiceAssignment;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProjectServiceAssignmentRepository
        extends JpaRepository<ProjectServiceAssignment, ProjectServiceAssignment.Key> {

    List<ProjectServiceAssignment> findByProjectId(long projectId);

    @Query("select a.projectId from ProjectServiceAssignment a where a.serviceId = :serviceId")
    Set<Long> findProjectIds(long serviceId);

    @Query("""
            select a.serviceId from ProjectServiceAssignment a
            where a.projectId = :projectId and a.serviceId in :serviceIds
            """)
    Set<Long> findServiceIds(long projectId, Collection<Long> serviceIds);
}
