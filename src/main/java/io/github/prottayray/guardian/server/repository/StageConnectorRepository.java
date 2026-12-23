package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.StageConnector;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StageConnectorRepository extends JpaRepository<StageConnector, StageConnector.Key> {

    @Query("""
            select c from StageConnector c
            where c.flowVersionId in :versionIds order by c.fromStageId, c.toStageId
            """)
    List<StageConnector> findByVersions(Collection<Long> versionIds);
}
