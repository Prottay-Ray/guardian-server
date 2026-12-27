package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.DeliveredStage;
import io.github.prottayray.guardian.server.model.RequestUse;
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

    // What the flows that are on in an environment check, for these services and matchers.
    @Query("""
            select new io.github.prottayray.guardian.server.model.RequestUse(
              setting.id, f.projectId, s.serviceId, i.requestMatcher, v.sharesRequests)
            from FlowSetting setting join Flow f on f.id = setting.flowId
              join FlowVersion v on v.id = setting.flowVersionId
              join Stage s on s.flowVersionId = v.id join s.identifier i
            where setting.environmentId = :environmentId and setting.flowId <> :flowId
              and setting.enabled and setting.enforcementMode <> :withoutChecks
              and s.serviceId in :serviceIds and trim(i.requestMatcher) in :matchers
            """)
    List<RequestUse> findUsesInOtherFlows(
            long flowId,
            long environmentId,
            Collection<Long> serviceIds,
            Collection<String> matchers,
            EnforcementMode withoutChecks);

    // The database cascades to identifiers, validators and connectors.
    @Modifying(flushAutomatically = true)
    @Query("delete from Stage s where s.flowVersionId = :versionId")
    void deleteByVersion(long versionId);
}
