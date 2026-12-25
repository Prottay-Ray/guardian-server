package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.DeliverableVersion;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FlowVersionRepository extends JpaRepository<FlowVersion, Long> {

    List<FlowVersion> findByFlowIdAndIdLessThanOrderByIdDesc(long flowId, long id, Limit limit);

    Optional<FlowVersion> findByIdAndFlowId(long id, long flowId);

    Optional<FlowVersion> findFirstByFlowIdOrderByVersionDesc(long flowId);

    Optional<FlowVersion> findBySavedBySessionId(UUID sessionId);

    List<FlowVersion> findBySavedBySessionIdIn(Collection<UUID> sessionIds);

    @Query("""
            select v from FlowVersion v
            where v.flowId in :flowIds
              and v.version = (select max(n.version) from FlowVersion n where n.flowId = v.flowId)
            """)
    List<FlowVersion> findNewest(Collection<Long> flowIds);

    boolean existsByFlowId(long flowId);

    // An audience without its own setting uses the one of the whole environment, which has the empty ID.
    // So does a caller without an audience.
    @Query("""
            select v.id, f.id, f.name, setting.enabled, setting.enforcementMode, setting.flowVersionId,
              audience.effectiveAt, audience.previousVersionId
            from FlowVersion v
              join Flow f on f.id = v.flowId
              join FlowSetting setting on setting.flowId = f.id and setting.environmentId = :environmentId
              join setting.audiences audience
            where exists (select 1 from Stage s where s.flowVersionId = v.id and s.serviceId = :serviceId)
              and (audience.audienceId = :audienceId
                or audience.audienceId = '' and not exists (
                  select 1 from FlowSetting other join other.audiences own
                  where own.flowId = f.id and own.environmentId = :environmentId and own.audienceId = :audienceId))
              and exists (
                select 1 from FlowPublication p
                where p.newState.flowVersionId = v.id and p.environmentId = :environmentId
                  and (array_length(p.newState.audienceIds) = 0
                    or array_contains(p.newState.audienceIds, :audienceId)))
            order by v.id
            """)
    List<DeliverableVersion> findDeliverable(long serviceId, long environmentId, String audienceId);
}
