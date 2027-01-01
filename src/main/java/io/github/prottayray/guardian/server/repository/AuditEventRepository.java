package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.model.AuditChange;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditEvent;
import io.github.prottayray.guardian.server.model.AuditFilter;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

// Uses SQL because entries are only added and read, never loaded to be changed.
@Slf4j
@Repository
@RequiredArgsConstructor
public class AuditEventRepository {

    private static final String EVENTS_WITH_NAMES = """
            select e.id, e.at, e.action, e.actor_type, e.system_part, e.actor_id, actor.display_name actor_name,
              e.agent_token_id, agent.name agent_name,
              host(e.address) address, e.request_id, e.object_type, e.object_id,
              coalesce(object.name, %s) object_name,
              e.object_id is not null and object.name is null object_deleted,
              e.affected_user_id, affected.display_name affected_user_name,
              e.environment_id,
              coalesce(environment.name, %s) environment_name, e.changes::text, e.publication_id
            from audit_event e
              left join app_user actor on actor.id = e.actor_id
              left join agent_token agent on agent.id = e.agent_token_id
              left join app_user affected on affected.id = e.affected_user_id
              left join environment on environment.id = e.environment_id
              cross join lateral (select case e.object_type
                when 'USER' then affected.display_name
                when 'PROJECT' then (select name from project where id = e.object_id)
                when 'FLOW' then (select name from flow where id = e.object_id)
                when 'SERVICE' then (select name from service where id = e.object_id)
                when 'ENVIRONMENT' then (select name from environment where id = e.object_id)
                when 'AGENT_TOKEN' then (select name from agent_token where id = e.object_id)
              end) object (name)
            """.formatted(
                    deletedName("e.object_type", "e.object_id"), deletedName("'ENVIRONMENT'", "e.environment_id"));

    // A flow belongs to the project where it is now. One that was deleted belongs to none.
    private static final String ABOUT_SELECTION = """
            (e.object_type = 'PROJECT' and e.object_id = any(cast(:projectIds as bigint[]))
              or e.object_type = 'FLOW' and e.object_id in (
                select id from flow
                where id = any(cast(:flowIds as bigint[])) or project_id = any(cast(:projectIds as bigint[]))))""";

    // A shorter retention can remove many entries at once.
    private static final Duration LONGEST_REMOVAL = Duration.ofMinutes(10);

    private final JdbcClient jdbc;
    private final JdbcOperations connections;
    private final JsonMapper jsonMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public AuditEntry.Stored add(AuditEntry entry, AuditOrigin origin) {
        AuditEntry.Stored stored = jdbc.sql("""
                        insert into audit_event (
                          action, actor_type, system_part, actor_id, agent_token_id, address, request_id, object_type, object_id,
                          affected_user_id, environment_id, changes, publication_id)
                        values (?, ?::audit_actor, ?, ?, ?, ?::inet, ?, ?, ?, ?, ?, ?::jsonb, ?)
                        returning id, at
                        """)
                .params(
                        entry.action().name(),
                        origin.actor().name(),
                        nameOf(origin.systemPart()),
                        origin.actorId(),
                        origin.agentTokenId(),
                        origin.address(),
                        origin.requestId(),
                        entry.action().getObject().name(),
                        entry.objectId(),
                        entry.affectedUserId(),
                        entry.environmentId(),
                        jsonMapper.writeValueAsString(entry.changes()),
                        entry.publicationId())
                .query((row, number) -> new AuditEntry.Stored(
                        row.getLong("id"), row.getTimestamp("at").toInstant()))
                .single();
        log.debug("Added {} of object {} to the audit log", entry.action(), entry.objectId());
        return stored;
    }

    // Everything a caller sends is bound as a parameter.
    public List<AuditEvent> find(AuditFilter filter, long beforeId, Limit limit) {
        StringJoiner conditions = new StringJoiner(" and ", " where ", "");
        Map<String, Object> parameters = new HashMap<>(Map.of("beforeId", beforeId, "limit", limit.max()));
        conditions.add("e.id < :beforeId");
        // Never without this condition: after a way back to this release, a later one may have left actions of its own.
        conditions.add("e.action in (:actions)");
        parameters.put(
                "actions",
                (filter.actions().isEmpty() ? List.of(AuditAction.values()) : filter.actions())
                        .stream().map(Enum::name).toList());
        equalTo("e.actor_type::text", nameOf(filter.actorType()), conditions, parameters);
        equalTo("e.actor_id", filter.actorId(), conditions, parameters);
        equalTo("e.agent_token_id", filter.agentTokenId(), conditions, parameters);
        equalTo("e.affected_user_id", filter.affectedUserId(), conditions, parameters);
        equalTo("e.object_type", nameOf(filter.objectType()), conditions, parameters);
        equalTo("e.object_id", filter.objectId(), conditions, parameters);
        equalTo("e.environment_id", filter.environmentId(), conditions, parameters);
        aboutSelection(filter, conditions, parameters);
        during(filter, conditions, parameters);
        log.debug("Searching the audit log{}", conditions);
        return jdbc.sql(EVENTS_WITH_NAMES + conditions + " order by e.id desc limit :limit")
                .params(parameters)
                .query((row, number) -> toEvent(row))
                .list();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long removeBefore(Instant time) {
        waitLongerForThisTransaction();
        long removed = jdbc.sql("select remove_audit_events(?)")
                .param(Timestamp.from(time))
                .query(Long.class)
                .single();
        log.debug("Removed {} entries of the audit log", removed);
        return removed;
    }

    // The pool sets the usual timeout again when the connection comes back.
    private void waitLongerForThisTransaction() {
        connections.execute((ConnectionCallback<@Nullable Void>) connection -> {
            connection.setNetworkTimeout(Runnable::run, Math.toIntExact(LONGEST_REMOVAL.toMillis()));
            return null;
        });
    }

    // The entry about the deletion has the last name. It is the newest entry of the object, so it is removed last.
    private static String deletedName(String type, String id) {
        return """
                (select change ->> 'before'
                  from audit_event deletion, jsonb_array_elements(deletion.changes) change
                  where deletion.object_type = %s and deletion.object_id = %s
                    and deletion.action = deletion.object_type || '_DELETED' and change ->> 'field' = 'name'
                  limit 1)""".formatted(type, id);
    }

    private static void equalTo(
            String column, @Nullable Object value, StringJoiner conditions, Map<String, Object> parameters) {
        if (value != null) {
            String parameter = "value" + parameters.size();
            conditions.add(column + " = :" + parameter);
            parameters.put(parameter, value);
        }
    }

    private static void aboutSelection(AuditFilter filter, StringJoiner conditions, Map<String, Object> parameters) {
        if (filter.selection() != null) {
            conditions.add(ABOUT_SELECTION);
            parameters.put("projectIds", filter.selection().projectIds().toArray(Long[]::new));
            parameters.put("flowIds", filter.selection().flowIds().toArray(Long[]::new));
        }
    }

    private static void during(AuditFilter filter, StringJoiner conditions, Map<String, Object> parameters) {
        if (filter.from() != null) {
            conditions.add("e.at >= :from");
            parameters.put("from", Timestamp.from(filter.from()));
        }
        if (filter.to() != null) {
            conditions.add("e.at < :to");
            parameters.put("to", Timestamp.from(filter.to()));
        }
    }

    private static @Nullable String nameOf(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }

    private AuditEvent toEvent(ResultSet row) throws SQLException {
        return new AuditEvent(
                row.getLong("id"),
                row.getTimestamp("at").toInstant(),
                AuditAction.valueOf(row.getString("action")),
                AuditActor.valueOf(row.getString("actor_type")),
                row.getString("system_part") == null ? null : SystemPart.valueOf(row.getString("system_part")),
                row.getObject("actor_id", Long.class),
                row.getString("actor_name"),
                row.getObject("agent_token_id", Long.class),
                row.getString("agent_name"),
                row.getString("address"),
                row.getString("request_id"),
                AuditObject.valueOf(row.getString("object_type")),
                row.getObject("object_id", Long.class),
                row.getString("object_name"),
                row.getBoolean("object_deleted"),
                row.getObject("affected_user_id", Long.class),
                row.getString("affected_user_name"),
                row.getObject("environment_id", Long.class),
                row.getString("environment_name"),
                List.of(jsonMapper.readValue(row.getString("changes"), AuditChange[].class)),
                row.getObject("publication_id", Long.class));
    }
}
