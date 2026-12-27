package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FlowSettingRepository extends JpaRepository<FlowSetting, Long> {

    @EntityGraph(attributePaths = "audiences")
    List<FlowSetting> findByFlowIdInOrderByEnvironmentIdAscIdAsc(Collection<Long> flowIds);

    // All settings of the flows that these settings belong to.
    @EntityGraph(attributePaths = "audiences")
    @Query("""
            select s from FlowSetting s
            where s.flowId in (select named.flowId from FlowSetting named where named.id in :ids)
            order by s.environmentId, s.id
            """)
    List<FlowSetting> findOfSameFlows(Collection<Long> ids);

    @EntityGraph(attributePaths = "audiences")
    List<FlowSetting> findByFlowIdAndEnvironmentId(long flowId, long environmentId);

    @Query("""
            select distinct s from FlowSetting s left join fetch s.audiences
            where s.start.startedAt is null
            order by s.id
            """)
    List<FlowSetting> findWaiting();

    Optional<FlowSetting> findByIdAndFlowIdAndEnvironmentId(long id, long flowId, long environmentId);

    @Query("select count(setting) > 0 from FlowSetting setting where setting.flowId = :flowId and setting.enabled")
    boolean existsEnabledByFlow(long flowId);
}
