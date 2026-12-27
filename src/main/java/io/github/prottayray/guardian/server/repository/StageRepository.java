package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.model.DeliveredStage;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StageRepository extends JpaRepository<Stage, Long> {

    @Query("""
            select s from Stage s left join fetch s.identifier left join fetch s.validator
            where s.flowVersionId in :versionIds order by s.id
            """)
    List<Stage> findByVersions(Collection<Long> versionIds);

    @Query("""
            select new io.github.prottayray.guardian.server.model.DeliveredStage(
              v.randomId, v.flowId, s.stageKey, s.serviceId, i.requestMatcher)
            from Stage s join FlowVersion v on v.id = s.flowVersionId left join s.identifier i
            where v.id in :versionIds and s.serviceId = :serviceId
            """)
    List<DeliveredStage> findOfService(Collection<Long> versionIds, long serviceId);

    // The database cascades to identifiers, validators and connectors.
    @Modifying(flushAutomatically = true)
    @Query("delete from Stage s where s.flowVersionId = :versionId")
    void deleteByVersion(long versionId);
}
