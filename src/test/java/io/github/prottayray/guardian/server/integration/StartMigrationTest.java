package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.LongestRun;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.LongStream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

// Version 26 of the schema, with settings that still waited for their time, and with flows of every shape.
class StartMigrationTest extends IntegrationTest {

    private static final String SCHEMA = "before_start";
    private static final int FLOWS = 150;

    @Autowired
    private JdbcConnectionDetails connection;

    private DriverManagerDataSource dataSource;
    private JdbcClient old;

    @BeforeEach
    void installEarlierSchema() {
        String url = connection.getJdbcUrl();
        dataSource = new DriverManagerDataSource(
                url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA,
                connection.getUsername(),
                connection.getPassword());
        old = JdbcClient.create(dataSource);
        migrate("25");
        old.sql("""
                        insert into app_user (email, display_name, password_hash, role, status)
                        values ('a@guardian.test', 'A', 'none', 'ADMIN', 'ACTIVE')
                        """).update();
        old.sql("insert into service (name, credential_rotation_grace_period_ms) values ('booking', 0)")
                .update();
        old.sql(
                        "insert into flow (name, project_id) select 'Flow ' || n, (select min(id) from project) from generate_series(1, 2) n")
                .update();
    }

    @AfterEach
    void removeSchema() {
        jdbc.sql("drop schema " + SCHEMA + " cascade").update();
    }

    @Test
    void whenVersionsAreMigrated_thenTheirLongestRunIsTheOneOfTheServer() {
        Random random = new Random(26);
        List<FlowGraph> graphs = LongStream.rangeClosed(1, FLOWS)
                .mapToObj(version -> insert(version, random))
                .toList();
        old.sql("update flow_version set status = 'FINALIZED'").update();

        migrate("26");

        List<Long> migrated = old.sql("select longest_run_ms from flow_version order by version")
                .query(Long.class)
                .list();
        assertThat(migrated).isEqualTo(graphs.stream().map(LongestRun::millisOf).toList());
        assertThat(migrated.stream().distinct().count()).isGreaterThan(FLOWS / 5);
    }

    @Test
    void whenVersionStillWaitedForItsTime_thenItWaitsForTheInstances() {
        old.sql(
                        "insert into flow_version (flow_id, version, status) select 1, n, 'FINALIZED' from generate_series(1, 2) n")
                .update();
        long started = insertSetting(1, "1 hour", null);
        long waiting = insertSetting(2, "-30 seconds", 1L);

        migrate("26");

        assertThat(rows("""
                        select s.id, s.started_at is null waits, s.waiting_publication_id is null no_entry,
                          coalesce(a.previous_version_id, 0) previous,
                          coalesce(a.previous_enforcement_mode::text, '') mode
                        from flow_setting s join flow_setting_audience a on a.setting_id = s.id order by s.id
                        """))
                .containsExactly(
                        Map.of("id", started, "waits", false, "no_entry", true, "previous", 0L, "mode", ""),
                        Map.of("id", waiting, "waits", true, "no_entry", false, "previous", 1L, "mode", "MONITOR"));
    }

    private long insertSetting(long environmentId, String age, Long previous) {
        old.sql(
                        "insert into flow_version_delivery (flow_id, environment_id, audience_id, flow_version_id, delivered_since, last_used_at) values (1, ?, '', 2, now(), now())")
                .param(environmentId)
                .update();
        // In one statement, because a setting without an audience is refused.
        return old.sql("""
                        with setting as (
                          insert into flow_setting (flow_id, environment_id, flow_version_id, enforcement_mode, enabled,
                            published_by, published_at, modified_by, modified_at)
                          values (1, :environmentId, 2, 'MONITOR', true, 1, now(), 1, now()) returning id),
                        audience as (
                          insert into flow_setting_audience (
                            setting_id, flow_id, environment_id, audience_id, effective_at, previous_version_id)
                          select id, 1, :environmentId, '', now() - cast(:age as interval), cast(:previous as bigint)
                          from setting)
                        insert into flow_publication (
                          flow_id, environment_id, setting_id, published_by, flow_version_id, audience_ids,
                          enforcement_mode, enabled)
                        select 1, :environmentId, id, 1, 2, '{}', 'MONITOR', true from setting returning setting_id
                        """)
                .param("environmentId", environmentId)
                .param("age", age)
                .param("previous", previous)
                .query(Long.class)
                .single();
    }

    private FlowGraph insert(long version, Random random) {
        FlowGraph graph = randomGraph(version, random);
        long versionId = old.sql(
                        "insert into flow_version (flow_id, version, status) values (2, ?, 'DRAFT') returning id")
                .param(version)
                .query(Long.class)
                .single();
        for (StageNode stage : graph.stages()) {
            long id = old.sql("""
                            insert into stage (flow_version_id, service_id, name, ttl_ms, stage_key)
                            values (?, 1, ?, ?, ?) returning id
                            """)
                    .params(versionId, stage.name(), stage.ttlMs(), stage.stageKey())
                    .query(Long.class)
                    .single();
            old.sql("insert into stage_validator (stage_id, repeat_max) values (?, ?)")
                    .params(id, stage.validator().repeatMax())
                    .update();
        }
        graph.connectors()
                .forEach(connector -> old.sql("""
                        insert into stage_connector (flow_version_id, from_stage_id, to_stage_id)
                        select a.flow_version_id, a.id, b.id from stage a join stage b using (flow_version_id)
                        where a.flow_version_id = ? and a.stage_key = ? and b.stage_key = ?
                        """)
                        .params(versionId, connector.fromStageKey(), connector.toStageKey())
                        .update());
        return graph;
    }

    // Up to six stages with some connectors, of which some lead back or to the stage itself.
    private static FlowGraph randomGraph(long version, Random random) {
        List<StageNode> stages = new ArrayList<>();
        List<Connector> connectors = new ArrayList<>();
        int count = 1 + random.nextInt(6);
        for (int from = 0; from < count; from++) {
            Long ttlMs = random.nextInt(8) == 0 ? null : 1000L + random.nextInt(400_000_000);
            Integer repeatMax = random.nextInt(4) == 0 ? null : 1 + random.nextInt(4);
            UUID key = new UUID(version, from);
            ValidatorSpec validator = new ValidatorSpec(null, null, null, repeatMax, null, null);
            stages.add(new StageNode(key, 1L, "S" + from, null, ttlMs, null, 0.0, 0.0, null, validator));
            for (int to = 0; to < count; to++) {
                if (random.nextInt(from < to ? 2 : 12) == 0) {
                    connectors.add(new Connector(key, new UUID(version, to)));
                }
            }
        }
        return new FlowGraph(true, false, stages, connectors);
    }

    private void migrate(String target) {
        Flyway.configure()
                .dataSource(dataSource)
                .schemas(SCHEMA)
                .target(target)
                .load()
                .migrate();
    }

    private List<Map<String, Object>> rows(String sql) {
        return old.sql(sql).query().listOfRows();
    }
}
