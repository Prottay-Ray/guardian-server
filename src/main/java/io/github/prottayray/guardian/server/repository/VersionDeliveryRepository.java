package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.DeliveredFlow;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.VersionDelivery;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
    static final int DAYS_AFTER_LAST_USE = Limits.RUN_DAYS + 1;

    private static final String DAYS = "days";

    // Starts with the service, so that the flows of all others cost nothing. The whole environment has the empty ID.
    private static final String DELIVERED = """
            with delivered as (
              select distinct d.flow_id, d.flow_version_id
              from (select distinct flow_version_id from stage where service_id = :serviceId) involved
                join flow_version_delivery d on d.flow_version_id = involved.flow_version_id
              where d.environment_id = :environmentId
                and d.audience_id in ('', :audienceId)
                and (d.last_used_at > now() - make_interval(days => :days)
                  or exists (
                    select 1 from flow_setting_audience a join flow_setting s on s.id = a.setting_id
                    where a.flow_id = d.flow_id and a.environment_id = d.environment_id
                      and a.audience_id = d.audience_id
                      and d.flow_version_id in (s.flow_version_id, a.previous_version_id)))
            )
            """;
    // An audience without its own setting uses the one of the whole environment.
    private static final String SETTING_OF_CALLER = """
            cross join lateral (
              select a.setting_id, a.effective_at, a.previous_version_id from flow_setting_audience a
              where a.flow_id = f.id and a.environment_id = :environmentId and a.audience_id in ('', :audienceId)
              order by a.audience_id = ''
              limit 1) used
            """;
    private final JdbcClient jdbc;

    // Looks up each random ID by itself. With a join, PostgreSQL reads all versions of all flows for them.
    public List<DeliveredFlow> findFlows(SdkIdentity caller) {
        List<DeliveredFlow> flows = prepare(caller, DELIVERED + """
                        select f.id, f.project_id, f.name, s.enabled, s.enforcement_mode, used.effective_at,
                          published.random_id published_id, previous.random_id previous_id, versions.random_ids
                        from (
                            select d.flow_id, array_agg(
                              (select v.random_id from flow_version v where v.id = d.flow_version_id)
                              order by d.flow_version_id desc) random_ids
                            from delivered d
                            group by d.flow_id) versions
                          join flow f on f.id = versions.flow_id
                        """ + SETTING_OF_CALLER + """
                          join flow_setting s on s.id = used.setting_id
                          join flow_version published on published.id = s.flow_version_id
                          left join flow_version previous on previous.id = used.previous_version_id
                        order by f.id
                        """)
                .query((row, number) -> toFlow(row))
                .list();
        log.debug("Found {} flows for {}", flows.size(), caller);
        return flows;
    }

    public List<Long> findVersionIds(SdkIdentity caller, Collection<UUID> requestedIds) {
        List<Long> versionIds = prepare(caller, DELIVERED + """
                        select v.id
                        from delivered d
                          join flow f on f.id = d.flow_id
                          join flow_version v on v.id = d.flow_version_id
                        """ + SETTING_OF_CALLER + """
                        where v.random_id in (:requestedIds)
                        """)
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

    /*
     * The settings with which flows check requests of a service now, or with earlier versions for older runs. A version
     * belongs to the settings of its audience. When that has none any more, it belongs to all of them.
     */
    public List<Long> findSettingIdsWithService(long serviceId) {
        List<Long> settingIds = jdbc.sql("""
                        select distinct s.id
                        from flow_setting s
                          join flow_version_delivery d on d.flow_id = s.flow_id and d.environment_id = s.environment_id
                            and (d.flow_version_id = s.flow_version_id
                              or d.last_used_at > now() - make_interval(days => :days))
                        where s.enabled and exists (
                          select 1 from stage
                          where stage.flow_version_id = d.flow_version_id and stage.service_id = :serviceId)
                          and coalesce((
                            select bool_or(a.setting_id = s.id) from flow_setting_audience a
                            where a.flow_id = d.flow_id and a.environment_id = d.environment_id
                              and a.audience_id = d.audience_id), true)
                        order by s.id
                        """)
                .param(DAYS, DAYS_AFTER_LAST_USE)
                .param("serviceId", serviceId)
                .query(Long.class)
                .list();
        log.debug("Service {} is in {} settings that are switched on", serviceId, settingIds.size());
        return settingIds;
    }

    private JdbcClient.StatementSpec prepare(SdkIdentity caller, String sql) {
        return jdbc.sql(sql)
                .param("serviceId", caller.serviceId())
                .param("environmentId", caller.environmentId())
                .param("audienceId", Objects.requireNonNullElse(caller.audienceId(), ""))
                .param(DAYS, DAYS_AFTER_LAST_USE);
    }

    private static DeliveredFlow toFlow(ResultSet row) throws SQLException {
        Array versionIds = row.getArray("random_ids");
        return new DeliveredFlow(
                row.getLong("id"),
                row.getLong("project_id"),
                row.getString("name"),
                row.getBoolean("enabled"),
                EnforcementMode.valueOf(row.getString("enforcement_mode")),
                row.getObject("published_id", UUID.class),
                row.getTimestamp("effective_at").toInstant(),
                row.getObject("previous_id", UUID.class),
                List.of((UUID[]) versionIds.getArray()));
    }
}
