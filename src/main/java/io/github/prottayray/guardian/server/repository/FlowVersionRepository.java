package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.VersionReference;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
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

    // Each row is an ID and the number that people see.
    @Query("select v.id, v.version from FlowVersion v where v.id in :ids")
    List<Object[]> findNumberRows(Collection<Long> ids);

    default Map<Long, Integer> findNumbers(Collection<Long> ids) {
        return ids.isEmpty()
                ? Map.of()
                : findNumberRows(ids).stream()
                        .collect(Collectors.toMap(row -> (Long) row[0], row -> ((Number) row[1]).intValue()));
    }

    @Query("""
            select new io.github.prottayray.guardian.server.model.VersionReference(v.randomId, v.flowId)
            from FlowVersion v where v.randomId in :randomIds
            """)
    List<VersionReference> findReferences(Collection<UUID> randomIds);

    boolean existsByFlowId(long flowId);
}
