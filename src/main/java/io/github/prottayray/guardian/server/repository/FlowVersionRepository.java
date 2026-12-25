package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowVersion;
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
}
