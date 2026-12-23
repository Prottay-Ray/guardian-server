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

    @Query("""
            select v.id, f.id, f.name, f.status, f.publishedVersionId
            from FlowVersion v join Flow f on f.id = v.flowId
            where exists (select 1 from Stage s where s.flowVersionId = v.id and s.serviceId = :serviceId)
              and exists (select 1 from FlowPublication p where p.flowVersionId = v.id)
            order by v.id
            """)
    List<DeliverableVersion> findDeliverable(long serviceId);
}
