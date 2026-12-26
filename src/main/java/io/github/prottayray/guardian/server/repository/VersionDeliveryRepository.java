package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.DeliveredFlow;
import io.github.prottayray.guardian.server.model.DeliveredVersion;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.VersionDelivery;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/*
 * The versions that a run can still use. Everyone gets those of the whole environment, also with a setting of their
 * own, so that they have them when that setting is removed.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class VersionDeliveryRepository {

    // One day more than a run can take, because new runs use a replaced version for another minute, and clocks differ.
    private static final String DAYS = "days";
    private static final int DAYS_AFTER_LAST_USE = Limits.RUN_DAYS + 1;

    // An audience without its own setting uses the one of the whole environment, which has the empty ID.
    private static final String DELIVERED = """
            from flow f
              join flow_setting_audience a on a.flow_id = f.id and a.environment_id = :environmentId
                and a.audience_id = (
                  select max(any_of.audience_id) from flow_setting_audience any_of
                  where any_of.flow_id = f.id and any_of.environment_id = :environmentId
                    and any_of.audience_id in ('', :audienceId))
              join flow_setting s on s.id = a.setting_id
              join flow_version_delivery d on d.flow_id = f.id and d.environment_id = :environmentId
                and d.audience_id in ('', :audienceId)
            where (d.last_used_at > now() - make_interval(days => :days)
                or exists (
                  select 1 from flow_setting_audience user_a join flow_setting user_s on user_s.id = user_a.setting_id
                  where user_a.flow_id = d.flow_id and user_a.environment_id = d.environment_id
                    and user_a.audience_id = d.audience_id
                    and d.flow_version_id in (user_s.flow_version_id, user_a.previous_version_id)))
              and exists (
                select 1 from stage where stage.flow_version_id = d.flow_version_id and stage.service_id = :serviceId)
            """;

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

    public List<DeliveredFlow> findFlows(SdkIdentity caller) {
        List<DeliveredFlow> flows = prepare(caller, """
                        select f.id, f.name, s.enabled, s.enforcement_mode, s.flow_version_id, a.effective_at,
                          a.previous_version_id,
                          array_agg(distinct d.flow_version_id order by d.flow_version_id desc) version_ids
                        """ + DELIVERED + """
                        group by f.id, s.id, a.effective_at, a.previous_version_id
                        order by f.id
                        """)
                .query((row, number) -> toFlow(row))
                .list();
        log.debug("Found {} flows for {}", flows.size(), caller);
        return flows;
    }

    public List<Long> findVersionIds(SdkIdentity caller, Collection<Long> requestedIds) {
        List<Long> versionIds = prepare(
                        caller,
                        "select distinct d.flow_version_id " + DELIVERED + " and d.flow_version_id in (:requestedIds)")
                .param("requestedIds", requestedIds)
                .query(Long.class)
                .list();
        log.debug("{} may load {} of {} versions", caller, versionIds.size(), requestedIds.size());
        return versionIds;
    }

    // Callers must hold the lock on the flow.
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUse(long flowId, long environmentId, Instant now) {
        jdbc.sql("""
                        insert into flow_version_delivery (
                          flow_id, environment_id, audience_id, flow_version_id, delivered_since, last_used_at)
                        select a.flow_id, a.environment_id, a.audience_id, used.version_id, :now, :now
                        from flow_setting_audience a join flow_setting s on s.id = a.setting_id
                          cross join lateral (values (s.flow_version_id), (a.previous_version_id)) used (version_id)
                        where a.flow_id = :flowId and a.environment_id = :environmentId
                          and used.version_id is not null
                        on conflict (flow_id, environment_id, audience_id, flow_version_id)
                          do update set last_used_at = excluded.last_used_at
                        """)
                .param("flowId", flowId)
                .param("environmentId", environmentId)
                .param("now", Timestamp.from(now))
                .update();
        log.debug("Recorded the versions of flow {} that environment {} uses", flowId, environmentId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void forgetUnused(long flowId, long environmentId, Instant now) {
        int forgotten = jdbc.sql("""
                        delete from flow_version_delivery
                        where flow_id = ? and environment_id = ? and last_used_at <= ?
                        """)
                .params(flowId, environmentId, Timestamp.from(now.minus(Duration.ofDays(DAYS_AFTER_LAST_USE))))
                .update();
        log.debug("Forgot {} deliveries of flow {} in environment {}", forgotten, flowId, environmentId);
    }

    public List<VersionDelivery> findByVersion(long flowId, long environmentId, long versionId) {
        List<VersionDelivery> deliveries = jdbc.sql("""
                        select audience_id, delivered_since from flow_version_delivery
                        where flow_id = ? and environment_id = ? and flow_version_id = ?
                        """)
                .params(flowId, environmentId, versionId)
                .query((row, number) -> new VersionDelivery(
                        row.getString("audience_id"),
                        row.getTimestamp("delivered_since").toInstant()))
                .list();
        log.debug("Version {} is delivered to {} audiences", versionId, deliveries.size());
        return deliveries;
    }

    // The flows that check requests of a service now, or whose earlier versions still do for older runs.
    public List<Long> findFlowIdsWithService(long serviceId) {
        List<Long> flowIds = jdbc.sql("""
                        select distinct s.flow_id
                        from flow_setting s
                          join flow_version_delivery d on d.flow_id = s.flow_id and d.environment_id = s.environment_id
                            and (d.flow_version_id = s.flow_version_id
                              or d.last_used_at > now() - make_interval(days => :days))
                        where s.enabled and exists (
                          select 1 from stage
                          where stage.flow_version_id = d.flow_version_id and stage.service_id = :serviceId)
                        order by s.flow_id
                        """)
                .param(DAYS, DAYS_AFTER_LAST_USE)
                .param("serviceId", serviceId)
                .query(Long.class)
                .list();
        log.debug("Service {} is in {} flows that are switched on", serviceId, flowIds.size());
        return flowIds;
    }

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
                .param(DAYS, DAYS_AFTER_LAST_USE)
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
                .param(DAYS, DAYS_AFTER_LAST_USE)
                .param("flowId", flowId)
                .param("projectId", projectId)
                .query(String.class)
                .list();
        log.debug("Project {} lacks {} services of earlier versions of flow {}", projectId, names.size(), flowId);
        return names;
    }

    private JdbcClient.StatementSpec prepare(SdkIdentity caller, String sql) {
        return jdbc.sql(sql)
                .param("serviceId", caller.serviceId())
                .param("environmentId", caller.environmentId())
                .param("audienceId", Objects.requireNonNullElse(caller.audienceId(), ""))
                .param(DAYS, DAYS_AFTER_LAST_USE);
    }

    private static DeliveredFlow toFlow(ResultSet row) throws SQLException {
        Array versionIds = row.getArray("version_ids");
        return new DeliveredFlow(
                row.getLong("id"),
                row.getString("name"),
                row.getBoolean("enabled"),
                EnforcementMode.valueOf(row.getString("enforcement_mode")),
                row.getLong("flow_version_id"),
                row.getTimestamp("effective_at").toInstant(),
                row.getObject("previous_version_id", Long.class),
                List.of((Long[]) versionIds.getArray()));
    }
}
