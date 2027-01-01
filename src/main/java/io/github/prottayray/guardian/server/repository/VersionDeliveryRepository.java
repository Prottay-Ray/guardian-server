package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.DeliveredFlow;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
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

    // Starts with the service, so that the flows of all others cost nothing. The whole environment has the empty ID.
    private static final String DELIVERED = """
            with delivered as (
              select distinct d.flow_id, d.flow_version_id
              from (select distinct flow_version_id from stage where service_id = :serviceId) involved
                join flow_version_delivery d on d.flow_version_id = involved.flow_version_id
              where d.environment_id = :environmentId
                and d.audience_id in ('', :audienceId)
                and (d.kept_until > now()
                  or exists (
                    select 1 from flow_setting_audience a join flow_setting s on s.id = a.setting_id
                    where a.flow_id = d.flow_id and a.environment_id = d.environment_id
                      and a.audience_id = d.audience_id
                      and d.flow_version_id in (
                        s.flow_version_id, a.previous_version_id, a.fallback_version_id)))
            )
            """;
    // An audience without its own setting uses the one of the whole environment.
    private static final String SETTING_OF_CALLER = """
            cross join lateral (
              select a.setting_id, a.previous_version_id, a.previous_enforcement_mode, a.fallback_version_id
              from flow_setting_audience a
              where a.flow_id = f.id and a.environment_id = :environmentId and a.audience_id in ('', :audienceId)
              order by a.audience_id = ''
              limit 1) used
            """;
    private final JdbcClient jdbc;

    // Looks up each random ID by itself. With a join, PostgreSQL reads all versions of all flows for them.
    public List<DeliveredFlow> findFlows(SdkIdentity caller) {
        List<DeliveredFlow> flows = prepare(caller, DELIVERED + """
                        select f.id, f.project_id, f.name, s.enabled, versions.random_ids,
                          case when s.started_at is null
                            then least(s.enforcement_mode, used.previous_enforcement_mode)
                            else s.enforcement_mode end enforcement_mode,
                          published.random_id published_id, next.random_id next_id, fallback.random_id fallback_id
                        from (
                            select d.flow_id, array_agg(
                              (select v.random_id from flow_version v where v.id = d.flow_version_id)
                              order by d.flow_version_id desc) random_ids
                            from delivered d
                            group by d.flow_id) versions
                          join flow f on f.id = versions.flow_id
                        """ + SETTING_OF_CALLER + """
                          join flow_setting s on s.id = used.setting_id
                          left join flow_version published on published.id = case
                            when s.started_at is null then used.previous_version_id else s.flow_version_id end
                          left join flow_version next on next.id = s.flow_version_id
                            and s.started_at is null and s.flow_version_id is distinct from used.previous_version_id
                          left join flow_version fallback on fallback.id = case
                            when s.started_at is null then used.fallback_version_id else used.previous_version_id end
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
                .query((row, number) -> row.getLong("id"))
                .list();
        log.debug("{} may load {} of {} versions", caller, versionIds.size(), requestedIds.size());
        return versionIds;
    }

    /*
     * Keeps what new runs use, and what they may use instead, for as long as a run can last. That is a day more than
     * its stages take, because an instance without a connection goes on starting runs with a replaced version. No run
     * has a version that still waits, so that one only stays while a setting names it. Callers must hold the lock on
     * the flow.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUse(long flowId, long environmentId, Instant now) {
        jdbc.sql("""
                        insert into flow_version_delivery (
                          flow_id, environment_id, audience_id, flow_version_id, kept_until)
                        select a.flow_id, a.environment_id, a.audience_id, v.id, max(case when used.has_runs
                          then :now + coalesce(v.longest_run_ms, :longestRunMs) * interval '1 ms' + interval '1 day'
                          else :now end)
                        from flow_setting_audience a join flow_setting s on s.id = a.setting_id
                          cross join lateral (values
                            (s.flow_version_id, s.started_at is not null),
                            (a.previous_version_id, true),
                            (a.fallback_version_id, true)) used (version_id, has_runs)
                          join flow_version v on v.id = used.version_id
                        where a.flow_id = :flowId and a.environment_id = :environmentId
                        group by a.flow_id, a.environment_id, a.audience_id, v.id
                        on conflict (flow_id, environment_id, audience_id, flow_version_id)
                          do update set kept_until = greatest(flow_version_delivery.kept_until, excluded.kept_until)
                        """)
                .param("flowId", flowId)
                .param("environmentId", environmentId)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("longestRunMs", Limits.RUN_MS)
                .update();
        log.debug("Recorded the versions of flow {} that environment {} uses", flowId, environmentId);
    }

    // Those that a setting names come back with the next call of recordUse, which follows in the same transaction.
    @Transactional(propagation = Propagation.MANDATORY)
    public void forgetUnused(long flowId, long environmentId) {
        int forgotten = jdbc.sql("""
                        delete from flow_version_delivery
                        where flow_id = ? and environment_id = ? and kept_until <= clock_timestamp()
                        """).params(flowId, environmentId).update();
        log.debug("Forgot {} deliveries of flow {} in environment {}", forgotten, flowId, environmentId);
    }

    // Whether an audience can load it for older runs, so that whoever had it still has it.
    public boolean isKept(long flowId, long environmentId, String audienceId, long versionId, Instant now) {
        boolean kept = jdbc.sql("""
                        select exists (
                          select 1 from flow_version_delivery
                          where flow_id = :flowId and environment_id = :environmentId
                            and audience_id in ('', :audienceId) and flow_version_id = :versionId
                            and kept_until > :now)
                        """)
                .param("flowId", flowId)
                .param("environmentId", environmentId)
                .param("audienceId", audienceId)
                .param("versionId", versionId)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(Boolean.class)
                .single();
        log.debug("Version {} of flow {} is still delivered: {}", versionId, flowId, kept);
        return kept;
    }

    /*
     * The settings with which flows check requests of a service now, or with other versions for older runs. A version
     * belongs to the settings of its audience. When that has none any more, it belongs to all of them.
     */
    public List<Long> findSettingIdsWithService(long serviceId) {
        List<Long> settingIds = jdbc.sql("""
                        select distinct s.id
                        from flow_setting s
                          join flow_version_delivery d on d.flow_id = s.flow_id and d.environment_id = s.environment_id
                            and (d.flow_version_id = s.flow_version_id
                              or d.kept_until > now()
                              or (s.started_at is null and exists (
                                select 1 from flow_setting_audience w
                                where w.setting_id = s.id and w.previous_version_id = d.flow_version_id)))
                        where s.enabled and exists (
                          select 1 from stage
                          where stage.flow_version_id = d.flow_version_id and stage.service_id = :serviceId)
                          and coalesce((
                            select bool_or(a.setting_id = s.id) from flow_setting_audience a
                            where a.flow_id = d.flow_id and a.environment_id = d.environment_id
                              and a.audience_id = d.audience_id), true)
                        order by s.id
                        """)
                .param("serviceId", serviceId)
                .query((row, number) -> row.getLong("id"))
                .list();
        log.debug("Service {} is in {} settings that are switched on", serviceId, settingIds.size());
        return settingIds;
    }

    private JdbcClient.StatementSpec prepare(SdkIdentity caller, String sql) {
        return jdbc.sql(sql)
                .param("serviceId", caller.serviceId())
                .param("environmentId", caller.environmentId())
                .param("audienceId", Objects.requireNonNullElse(caller.audienceId(), ""));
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
                row.getObject("next_id", UUID.class),
                row.getObject("fallback_id", UUID.class),
                List.of((UUID[]) versionIds.getArray()));
    }
}
