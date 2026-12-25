package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FlowSettingRepository extends JpaRepository<FlowSetting, Long> {

    List<FlowSetting> findByFlowIdInOrderByEnvironmentIdAscIdAsc(Collection<Long> flowIds);

    List<FlowSetting> findByFlowIdAndEnvironmentId(long flowId, long environmentId);

    Optional<FlowSetting> findByIdAndFlowIdAndEnvironmentId(long id, long flowId, long environmentId);

    @Query(
            "select count(setting) > 0 from FlowSetting setting where setting.flowId = :flowId and setting.state.enabled")
    boolean existsEnabledByFlow(long flowId);
}
