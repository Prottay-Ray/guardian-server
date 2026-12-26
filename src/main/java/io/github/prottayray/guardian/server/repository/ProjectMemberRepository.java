package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.model.ProjectManager;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMember.Key> {

    List<ProjectMember> findByProjectId(long projectId);

    List<ProjectMember> findByUserIdAndProjectIdIn(long userId, Collection<Long> projectIds);

    @Query("select m.projectId from ProjectMember m where m.userId = :userId")
    List<Long> findProjectIds(long userId);

    @Query("""
            select m.projectId, u.displayName from ProjectMember m join AppUser u on u.id = m.userId
            where m.projectId in :projectIds and m.accessLevel = :level and u.status = :status
            order by lower(u.displayName), u.id
            """)
    List<ProjectManager> findMembers(Collection<Long> projectIds, AccessLevel level, UserStatus status);

    default List<ProjectManager> findActiveManagers(Collection<Long> projectIds) {
        return findMembers(projectIds, AccessLevel.MANAGER, UserStatus.ACTIVE);
    }

    boolean existsByUserIdAndAccessLevel(long userId, AccessLevel accessLevel);
}
