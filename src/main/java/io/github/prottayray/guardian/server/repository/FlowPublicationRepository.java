package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlowPublicationRepository extends JpaRepository<FlowPublication, Long> {

    List<FlowPublication> findByFlowIdAndIdLessThanOrderByIdDesc(long flowId, long id, Limit limit);
}
