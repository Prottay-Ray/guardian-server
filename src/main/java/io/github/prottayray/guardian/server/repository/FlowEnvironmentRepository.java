package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowEnvironment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FlowEnvironmentRepository extends JpaRepository<FlowEnvironment, Long> {

    List<FlowEnvironment> findByFlowIdInOrderByEnvironmentIdAscIdAsc(Collection<Long> flowIds);

    List<FlowEnvironment> findByFlowIdAndEnvironmentId(long flowId, long environmentId);

    Optional<FlowEnvironment> findByIdAndFlowIdAndEnvironmentId(long id, long flowId, long environmentId);

    @Query("select count(e) > 0 from FlowEnvironment e where e.flowId = :flowId and e.state.enabled")
    boolean existsEnabledByFlow(long flowId);
}
