package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowMember;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FlowMemberRepository extends JpaRepository<FlowMember, FlowMember.Key> {

    List<FlowMember> findByFlowId(long flowId);

    @Query("select distinct f.projectId from FlowMember m join Flow f on f.id = m.flowId where m.userId = :userId")
    List<Long> findProjectIds(long userId);

    List<FlowMember> findByUserIdAndFlowIdIn(long userId, Collection<Long> flowIds);

    @Query("""
            select count(m) > 0 from FlowMember m join Flow f on f.id = m.flowId
            where m.userId = :userId and f.projectId = :projectId
            """)
    boolean existsInProject(long userId, long projectId);
}
