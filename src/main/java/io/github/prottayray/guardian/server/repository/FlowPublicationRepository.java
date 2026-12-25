package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FlowPublicationRepository extends JpaRepository<FlowPublication, Long> {

    @Query("""
            select p from FlowPublication p
            where p.flowId = :flowId
              and (:environmentId is null or p.environmentId = :environmentId)
              and p.id < :id
            order by p.id desc
            """)
    List<FlowPublication> findPage(long flowId, @Nullable Long environmentId, long id, Limit limit);

    @Query("""
            select p from FlowPublication p
            where p.flowId = :flowId and p.environmentId = :environmentId and p.newState.flowVersionId = :versionId
            """)
    List<FlowPublication> findByVersion(long flowId, long environmentId, long versionId);

    boolean existsByEnvironmentId(long environmentId);

    @Query(nativeQuery = true, value = """
            select distinct audience_id
            from flow_publication p, unnest(p.audience_ids) audience_id
            where p.environment_id = :environmentId
              and (:admin
                or exists (select 1 from flow_member m where m.flow_id = p.flow_id and m.user_id = :userId)
                or exists (
                  select 1 from project_member m join flow f on f.project_id = m.project_id
                  where f.id = p.flow_id and m.user_id = :userId))
            order by audience_id
            limit :limit
            """)
    List<String> findAudienceIds(long environmentId, long userId, boolean admin, int limit);
}
