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

    Optional<FlowVersion> findByEditorSessionId(UUID editorSessionId);

    List<FlowVersion> findByEditorSessionIdIn(Collection<UUID> editorSessionIds);

    @Query("""
            select v from FlowVersion v
            where v.flowId in :flowIds
              and v.version = (select max(n.version) from FlowVersion n where n.flowId = v.flowId)
            """)
    List<FlowVersion> findNewest(Collection<Long> flowIds);

    boolean existsByFlowId(long flowId);

    // The setting that lists the audience comes before the one of the whole environment.
    // The audience is empty for a caller without one, which no setting lists.
    @Query("""
            select v.id, f.id, f.name, e.state.enabled, e.state.enforcementMode, e.state.flowVersionId
            from FlowVersion v
              join Flow f on f.id = v.flowId
              join FlowEnvironment e on e.flowId = f.id and e.environmentId = :environmentId
            where exists (select 1 from Stage s where s.flowVersionId = v.id and s.serviceId = :serviceId)
              and (array_contains(e.state.audienceIds, :audienceId)
                or array_length(e.state.audienceIds) = 0 and not exists (
                  select 1 from FlowEnvironment own
                  where own.flowId = f.id and own.environmentId = :environmentId
                    and array_contains(own.state.audienceIds, :audienceId)))
              and exists (
                select 1 from FlowPublication p
                where p.newState.flowVersionId = v.id and p.environmentId = :environmentId
                  and (array_length(p.newState.audienceIds) = 0
                    or array_contains(p.newState.audienceIds, :audienceId)))
            order by v.id
            """)
    List<DeliverableVersion> findDeliverable(long serviceId, long environmentId, String audienceId);
}
