package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.model.DeliveredVersion;
import java.sql.Types;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

// The versions that new runs no longer use, but that are still delivered for older runs.
@Slf4j
@Repository
@RequiredArgsConstructor
public class EarlierVersionRepository {

    private static final String DAYS = "days";

    // What runs from before still use, in environments where the flow is switched on.
    private static final String EARLIER = """
            from flow_version_delivery d
              join flow f on f.id = d.flow_id
              join flow_version v on v.id = d.flow_version_id
              join environment e on e.id = d.environment_id
            where d.last_used_at > now() - make_interval(days => :days)
              and exists (
                select 1 from flow_setting s
                where s.flow_id = d.flow_id and s.environment_id = d.environment_id and s.enabled)
              and not exists (
                select 1 from flow_setting s
                where s.flow_id = d.flow_id and s.environment_id = d.environment_id and s.enabled
                  and s.flow_version_id = d.flow_version_id)
            """;

    private final JdbcClient jdbc;

    // Those of flows that are switched on. A version that new runs use is not among them. Without a project, all count.
    public List<DeliveredVersion> findEarlierWithService(long serviceId, @Nullable Long projectId) {
        List<DeliveredVersion> versions = jdbc.sql("""
                        select f.id, f.name, v.version, e.id environment_id, e.name environment_name,
                          max(d.last_used_at) + make_interval(days => :days) delivered_until
                        """ + EARLIER + """
                          and (cast(:projectId as bigint) is null or f.project_id = :projectId)
                          and exists (
                            select 1 from stage where stage.flow_version_id = v.id and stage.service_id = :serviceId)
                        group by f.id, v.id, e.id
                        order by f.id, v.version desc, e.id
                        """)
                .param(DAYS, VersionDeliveryRepository.DAYS_AFTER_LAST_USE)
                .param("serviceId", serviceId)
                .param("projectId", projectId, Types.BIGINT)
                .query((row, number) -> new DeliveredVersion(
                        row.getLong("id"),
                        row.getString("name"),
                        row.getInt("version"),
                        row.getLong("environment_id"),
                        row.getString("environment_name"),
                        row.getTimestamp("delivered_until").toInstant()))
                .list();
        log.debug("Service {} is in {} earlier versions that are still delivered", serviceId, versions.size());
        return versions;
    }

    // Services of earlier versions that a project may not use.
    public List<String> findEarlierServicesOutside(long flowId, long projectId) {
        List<String> names = jdbc.sql("""
                        with earlier as (
                        select v.id
                        """ + EARLIER + """
                          and f.id = :flowId)
                        select name from service
                        where id in (select service_id from stage where flow_version_id in (select id from earlier))
                          and id not in (select service_id from project_service where project_id = :projectId)
                        """)
                .param(DAYS, VersionDeliveryRepository.DAYS_AFTER_LAST_USE)
                .param("flowId", flowId)
                .param("projectId", projectId)
                .query(String.class)
                .list();
        log.debug("Project {} lacks {} services of earlier versions of flow {}", projectId, names.size(), flowId);
        return names;
    }
}
