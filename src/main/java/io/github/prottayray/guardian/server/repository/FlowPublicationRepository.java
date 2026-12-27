package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowSelection;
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

    boolean existsByEnvironmentId(long environmentId);

    // Without project IDs, the access of the person is the only limit. Otherwise it is about these projects and flows.
    @Query(nativeQuery = true, value = """
            select distinct audience_id
            from flow_publication p, unnest(p.audience_ids) audience_id
            where p.environment_id = :environmentId and p.audience_ids <> '{}'
              and (:admin
                or exists (select 1 from flow_member m where m.flow_id = p.flow_id and m.user_id = :userId)
                or exists (
                  select 1 from project_member m join flow f on f.project_id = m.project_id
                  where f.id = p.flow_id and m.user_id = :userId))
              and (cast(:projectIds as bigint[]) is null
                or (select f.project_id from flow f where f.id = p.flow_id) = any(cast(:projectIds as bigint[]))
                or p.flow_id = any(cast(:flowIds as bigint[])))
            order by audience_id
            limit\s""" + Limits.AUDIENCE_SUGGESTIONS)
    List<String> findAudienceIds(
            long environmentId, long userId, Long @Nullable [] projectIds, Long @Nullable [] flowIds, boolean admin);

    default List<String> findAudienceIds(long environmentId, Caller caller) {
        FlowSelection selection = caller.selection().orElse(null);
        return findAudienceIds(
                environmentId,
                caller.userId(),
                selection == null ? null : selection.projectIds().toArray(Long[]::new),
                selection == null ? null : selection.flowIds().toArray(Long[]::new),
                caller.admin());
    }
}
