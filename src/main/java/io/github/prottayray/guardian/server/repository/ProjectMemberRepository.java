package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMember.Key> {

    List<ProjectMember> findByProjectId(long projectId);

    List<ProjectMember> findByUserIdAndProjectIdIn(long userId, Collection<Long> projectIds);

    boolean existsByUserIdAndAccessLevel(long userId, AccessLevel accessLevel);
}
