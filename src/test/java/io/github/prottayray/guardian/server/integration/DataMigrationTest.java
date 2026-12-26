package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class DataMigrationTest extends IntegrationTest {

    private static final String SCHEMA = "first_release";

    @Autowired
    private JdbcConnectionDetails connection;

    private DriverManagerDataSource dataSource;
    private JdbcClient old;

    @BeforeEach
    void installFirstRelease() {
        String url = connection.getJdbcUrl();
        dataSource = new DriverManagerDataSource(
                url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA,
                connection.getUsername(),
                connection.getPassword());
        old = JdbcClient.create(dataSource);
        migrate("1");
        insertData();
        migrate("5");
        insertSettings();
        migrate("15");
        insertAuditEvents();
        migrate("18");
        insertAgentTokens();
        migrate("latest");
    }

    @AfterEach
    void removeSchema() {
        jdbc.sql("drop schema " + SCHEMA + " cascade").update();
    }

    @Test
    void whenDataIsMigrated_thenEverythingBelongsToMain() {
        assertThat(rows("select name from project")).containsExactly(Map.of("name", "Main"));
        assertThat(rows("select distinct project_id from flow")).containsExactly(Map.of("project_id", 1L));
        assertThat(rows("select service_id from project_service")).containsExactly(Map.of("service_id", 1L));
    }

    @Test
    void whenDataIsMigrated_thenNothingWasDoneByAnAgent() {
        assertThat(rows("select count(*) from audit_event where agent_token_id is null"))
                .containsExactly(Map.of("count", 2L));
        assertThat(rows("select count(*) from flow_version where last_agent_id is not null"))
                .containsExactly(Map.of("count", 0L));
        assertThatThrownBy(() -> old.sql("""
                        insert into audit_event (action, actor_type, actor_id, object_type, changes)
                        values ('DRAFT_SAVED', 'AGENT', 1, 'FLOW', '[]')
                        """).update()).hasMessageContaining("ck_audit_event_agent");
    }

    @Test
    void whenDataIsMigrated_thenTokensOfAgentsStayAndCanOnlyBeRenewedWhenComplete() {
        assertThat(
                        rows(
                                "select id, revoked_by from agent_token where client_id_hash is null and revoked_at is not null"))
                .containsExactly(Map.of("id", 2L, "revoked_by", 1L));
        assertThat(old.sql("update agent_token set revoked_at = now() where id = 1")
                        .update())
                .isEqualTo(1);
        assertThatThrownBy(() -> old.sql("update agent_token set revoked_at = null where id = 2")
                        .update())
                .hasMessageContaining("agent_token_revoked_check");
        assertThatThrownBy(() -> old.sql("update agent_token set access_expires_at = now() where id = 1")
                        .update())
                .hasMessageContaining("agent_token_browser_check");
    }

    @Test
    void whenDataIsMigrated_thenPeopleKeepTheirLevel() {
        assertThat(rows("select id, role::text, authentication_version from app_user order by id"))
                .containsExactly(
                        Map.of("id", 1L, "role", "ADMIN", "authentication_version", 0L),
                        Map.of("id", 2L, "role", "MEMBER", "authentication_version", 1L),
                        Map.of("id", 3L, "role", "MEMBER", "authentication_version", 1L));
        assertThat(rows("select user_id, access_level::text from project_member order by user_id"))
                .containsExactly(
                        Map.of("user_id", 2L, "access_level", "EDITOR"),
                        Map.of("user_id", 3L, "access_level", "VIEWER"));
    }

    @Test
    void whenDataIsMigrated_thenEverybodyKeepsThePassword() {
        assertThat(rows("""
                        select count(*) from app_user
                        where password_hash = 'x' and issuer is null and subject is null and not emergency
                        """)).containsExactly(Map.of("count", 3L));
    }

    @Test
    void whenDataIsMigrated_thenSettingsAreInDevelopment() {
        assertThat(rows("""
                        select e.flow_id, n.type::text, e.flow_version_id, e.enforcement_mode::text, e.enabled
                        from flow_setting e join environment n on n.id = e.environment_id and n.id = 1 order by e.flow_id
                        """))
                .containsExactly(
                        Map.of(
                                "flow_id",
                                1L,
                                "type",
                                "DEVELOPMENT",
                                "flow_version_id",
                                2L,
                                "enforcement_mode",
                                "ENFORCE",
                                "enabled",
                                true),
                        Map.of(
                                "flow_id",
                                2L,
                                "type",
                                "DEVELOPMENT",
                                "flow_version_id",
                                3L,
                                "enforcement_mode",
                                "MONITOR",
                                "enabled",
                                false));
    }

    @Test
    void whenDataIsMigrated_thenFlowsAreActiveAndCredentialsInDevelopment() {
        assertThat(rows("select distinct status::text from flow")).containsExactly(Map.of("status", "ACTIVE"));
        assertThat(rows("select e.type::text from service_credential c join environment e on e.id = c.environment_id"))
                .containsExactly(Map.of("type", "DEVELOPMENT"));
    }

    @Test
    void whenDataIsMigrated_thenHistoryNamesTheModes() {
        assertThat(rows("""
                        select flow_version_id, enforcement_mode::text mode, enabled,
                          previous_version_id, previous_enforcement_mode::text previous_mode, previous_enabled
                        from flow_publication where previous_version_id is not null and environment_id = 1
                        """))
                .containsExactly(Map.of(
                        "flow_version_id",
                        2L,
                        "mode",
                        "ENFORCE",
                        "enabled",
                        true,
                        "previous_version_id",
                        1L,
                        "previous_mode",
                        "MONITOR",
                        "previous_enabled",
                        true));
        assertThat(rows("select id from flow_publication where environment_id = 1"))
                .hasSize(3);
    }

    @Test
    void whenDataIsMigrated_thenHistoryNamesItsSetting() {
        assertThat(rows("select id from flow_setting order by id"))
                .extracting(row -> row.get("id"))
                .containsExactly(1L, 2L, 4L, 5L);
        List<Object> settingIds = rows("select setting_id from flow_publication order by id").stream()
                .map(row -> row.get("setting_id"))
                .toList();
        assertThat(settingIds.subList(0, 3)).containsExactly(1L, 1L, 2L);
        // The first setting moved from one audience to another before it was removed. Both audiences were used again.
        Object removed = settingIds.get(3);
        assertThat(settingIds.subList(3, 8)).containsExactly(removed, removed, 4L, removed, 5L);
        assertThat((Long) removed).isGreaterThan(5);
    }

    @Test
    void whenDataIsMigrated_thenRunningVersionsStayInUse() {
        assertThat(rows("""
                        select a.setting_id, a.audience_id, coalesce(a.previous_version_id, 0) previous_version_id
                        from flow_setting_audience a join flow_setting s on s.id = a.setting_id
                        where a.effective_at = s.published_at order by a.setting_id
                        """))
                .containsExactly(
                        Map.of("setting_id", 1L, "audience_id", "", "previous_version_id", 1L),
                        Map.of("setting_id", 2L, "audience_id", "", "previous_version_id", 0L),
                        Map.of("setting_id", 4L, "audience_id", "a", "previous_version_id", 0L),
                        Map.of("setting_id", 5L, "audience_id", "b", "previous_version_id", 0L));
    }

    @Test
    void whenDataIsMigrated_thenEveryPublishedVersionStaysAvailable() {
        assertThat(rows("""
                        select environment_id, audience_id, flow_version_id from flow_version_delivery
                        where last_used_at >= delivered_since order by environment_id, audience_id, flow_version_id
                        """))
                .containsExactly(
                        Map.of("environment_id", 1L, "audience_id", "", "flow_version_id", 1L),
                        Map.of("environment_id", 1L, "audience_id", "", "flow_version_id", 2L),
                        Map.of("environment_id", 1L, "audience_id", "", "flow_version_id", 3L),
                        Map.of("environment_id", 2L, "audience_id", "a", "flow_version_id", 2L),
                        Map.of("environment_id", 2L, "audience_id", "b", "flow_version_id", 2L));
    }

    @Test
    void whenDataIsMigrated_thenCredentialsKeepTheirSecret() {
        assertThat(rows("select secret_ciphertext, status::text from service_credential"))
                .containsExactly(Map.of("secret_ciphertext", "c", "status", "ACTIVE"));
    }

    @Test
    void whenDataIsMigrated_thenFinalizedVersionsAreProtected() {
        assertThatThrownBy(() ->
                        old.sql("delete from stage where flow_version_id = 1").update())
                .hasMessageContaining("is finalized");
    }

    @Test
    void whenDataIsMigrated_thenEveryVersionHasItsRandomId() {
        assertThat(rows("select count(distinct random_id), count(*) as versions from flow_version"))
                .containsExactly(Map.of("count", 4L, "versions", 4L));
        assertThatThrownBy(() -> old.sql("update flow_version set random_id = gen_random_uuid() where id = 1")
                        .update())
                .hasMessageContaining("is finalized");
    }

    private void insertAuditEvents() {
        old.sql("""
                        insert into audit_event (action, actor_type, actor_id, object_type, changes) values
                          ('SIGNED_IN', 'PERSON', 1, 'USER', '[]'), ('AUDIT_EVENTS_REMOVED', 'SYSTEM', null, 'AUDIT_LOG', '[]')
                        """).update();
    }

    private void insertSettings() {
        List.of("""
                        insert into flow_environment (
                          flow_id, environment_id, audience_ids, flow_version_id, enforcement_mode, enabled,
                          published_by, published_at, modified_by, modified_at)
                        select 1, 2, audience_ids::varchar[], 2, 'MONITOR', true, 1, now(), 1, now()
                        from unnest(array['{removed}', '{a}', '{b}']) audience_ids
                        """, "delete from flow_environment where audience_ids = '{removed}'", """
                        insert into flow_publication (
                          flow_id, environment_id, published_by, previous_version_id, previous_audience_ids,
                          previous_enforcement_mode, previous_enabled, flow_version_id, audience_ids,
                          enforcement_mode, enabled) values
                          (1, 2, 1, null, null, null, null, 2, '{a}', 'MONITOR', true),
                          (1, 2, 1, 2, '{a}', 'MONITOR', true, 2, '{b}', 'MONITOR', true),
                          (1, 2, 1, null, null, null, null, 2, '{a}', 'MONITOR', true),
                          (1, 2, 1, 2, '{b}', 'MONITOR', true, null, null, null, null),
                          (1, 2, 1, null, null, null, null, 2, '{b}', 'MONITOR', true)
                        """)
                .forEach(sql -> old.sql(sql).update());
    }

    private void insertAgentTokens() {
        old.sql("""
                        insert into agent_token (user_id, name, token_hash, authentication_version, read_only,
                          all_projects, created_at, expires_at, revoked_at, revoked_by) values
                          (1, 'Laptop', repeat('a', 64), 0, false, true, now(), now() + interval '1 day', null, null),
                          (1, 'Old', repeat('b', 64), 0, false, true, now(), now() + interval '1 day', now(), 1)
                        """).update();
    }

    private void insertData() {
        List.of(
                        """
                        insert into app_user (email, display_name, password_hash, role, status) values
                          ('a@guardian.test', 'A', 'x', 'ADMIN', 'ACTIVE'),
                          ('e@guardian.test', 'E', 'x', 'EDITOR', 'ACTIVE'),
                          ('v@guardian.test', 'V', 'x', 'VIEWER', 'ACTIVE')
                        """,
                        "insert into service (name, credential_rotation_grace_period_ms) values ('booking', 0)",
                        """
                        insert into service_credential (service_id, type, secret_ciphertext) values (1, 'HMAC', 'c')
                        """,
                        "insert into flow (name, status) values ('On', 'ACTIVE'), ('Off', 'INACTIVE'), ('Draft', 'ACTIVE')",
                        """
                        insert into flow_version (flow_id, version, status, enforcement_mode) values
                          (1, 1, 'FINALIZED', 'MONITOR'), (1, 2, 'FINALIZED', 'ENFORCE'),
                          (2, 1, 'FINALIZED', 'MONITOR'), (3, 1, 'DRAFT', 'MONITOR')
                        """,
                        """
                        insert into flow_publication (flow_id, flow_version_id, previous_version_id, published_by) values
                          (1, 1, null, 1), (1, 2, 1, 1), (2, 3, null, 1)
                        """,
                        """
                        update flow set published_version_id = id + 1, published_by = 1, published_at = now() where id < 3
                        """,
                        "insert into stage (flow_version_id, service_id, name) values (1, 1, 'Search')")
                .forEach(sql -> old.sql(sql).update());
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
