package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class SchemaMigrationTest extends IntegrationTest {

    // Stands for everyone who has no setting of their own.
    private static final String WHOLE = "{\"\"}";
    private static final String ONE_SETTING = "flow_setting_audience_pkey";

    @Autowired
    private DataSource dataSource;

    private long userId;
    private long serviceId;
    private long flowA;
    private long flowB;
    private long versionA;
    private long versionB;

    @BeforeEach
    void seed() {
        userId = createUser("schema@guardian.test", "ADMIN");
        serviceId = insert(
                "insert into service (name, credential_rotation_grace_period_ms) values ('booking', 0) returning id");
        flowA = insert("insert into flow (project_id, name) values (1, 'A') returning id");
        flowB = insert("insert into flow (project_id, name) values (1, 'B') returning id");
        versionA = insert("insert into flow_version (flow_id, version) values (%d, 1) returning id".formatted(flowA));
        versionB = insert("insert into flow_version (flow_id, version) values (%d, 1) returning id".formatted(flowB));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "password_hash = null",
                "subject = 'a', issuer = 'https://id.test'",
                "subject = 'a', password_hash = null",
                "subject = 'a', issuer = 'https://id.test', password_hash = null, status = 'INVITED'",
                "subject = 'a', issuer = 'https://id.test', password_hash = null, emergency = true",
                "role = 'MEMBER', emergency = true"
            })
    void whenAccountCouldSignInInTwoWaysOrNone_thenItIsRejected(String change) {
        assertRejected("update app_user set " + change);
    }

    @Test
    void whenTwoAccountsBelongToOnePerson_thenTheSecondIsRejected() {
        createUser("other@guardian.test", "MEMBER");

        assertRejected("update app_user set subject = 'a', issuer = 'https://id.test', password_hash = null");
    }

    @Test
    void whenPublishedVersionBelongsToAnotherFlow_thenSettingIsRejected() {
        finish(versionB);
        assertRejected(setting(versionB, WHOLE));
    }

    @Test
    void whenSecondSettingCoversTheWholeEnvironment_thenItIsRejected() {
        finish(versionA);
        jdbc.sql(setting(versionA, WHOLE)).update();
        jdbc.sql(setting(versionA, "{team-a}")).update();

        assertRejected(setting(versionA, WHOLE));
    }

    @Test
    void whenPublicationReferencesAnotherFlowsVersion_thenItIsRejected() {
        assertRejected("""
                insert into flow_publication (
                  flow_id, environment_id, setting_id, flow_version_id, audience_ids, enforcement_mode, enabled,
                  published_by)
                values (%d, 1, 1, %d, '{}', 'MONITOR', true, %d)
                """.formatted(flowA, versionB, userId));
    }

    @Test
    void whenConnectorCrossesVersions_thenItIsRejected() {
        long stageA = insertStage(versionA);
        long stageB = insertStage(versionB);

        assertRejected(connector(stageA, stageB));
    }

    @Test
    void whenConnectorIsDuplicated_thenItIsRejected() {
        long from = insertStage(versionA);
        long to = insertStage(versionA);
        jdbc.sql(connector(from, to)).update();

        assertRejected(connector(from, to));
    }

    @Test
    void whenStageHasSecondIdentifier_thenItIsRejected() {
        long stage = insertStage(versionA);
        jdbc.sql(identifier(stage)).update();

        assertRejected(identifier(stage));
    }

    @Test
    void whenStageHasSecondValidator_thenItIsRejected() {
        String validator = "insert into stage_validator (stage_id) values (%d)".formatted(insertStage(versionA));
        jdbc.sql(validator).update();

        assertRejected(validator, "stage_validator_pkey");
    }

    @Test
    void whenStageIsDeleted_thenIdentifierValidatorAndConnectorsAreDeleted() {
        long from = insertStage(versionA);
        long to = insertStage(versionA);
        jdbc.sql(identifier(from)).update();
        jdbc.sql("insert into stage_validator (stage_id) values (%d)".formatted(from))
                .update();
        jdbc.sql(connector(from, to)).update();

        jdbc.sql("delete from stage where id = %d".formatted(from)).update();

        assertThat(insert("select count(*) from stage_identifier")).isZero();
        assertThat(insert("select count(*) from stage_validator")).isZero();
        assertThat(insert("select count(*) from stage_connector")).isZero();
        assertThat(insert("select count(*) from stage")).isEqualTo(1);
    }

    @Test
    void whenVersionIsDraft_thenItIsChangeableButHasNoSetting() {
        long stage = insertStage(versionA);
        jdbc.sql(identifier(stage)).update();
        jdbc.sql(connector(stage, insertStage(versionA))).update();

        assertRejected(setting(versionA, WHOLE), "needs a finalized version");
        assertThat(jdbc.sql("delete from flow_version where id = " + versionA).update())
                .isEqualTo(1);
        assertThat(insert("select count(*) from stage")).isZero();
    }

    @Test
    void whenVersionIsFinalized_thenNoPartOfItChanges() {
        long from = insertStage(versionA);
        long to = insertStage(versionA);
        jdbc.sql(identifier(from)).update();
        jdbc.sql("insert into stage_validator (stage_id) values (%d)".formatted(from))
                .update();
        jdbc.sql(connector(from, to)).update();
        long stageOfDraft = insertStage(versionB);
        finish(versionA);

        for (String sql : List.of(
                "update flow_version set status = 'DRAFT' where id = " + versionA,
                "update flow_version set context_propagation_enabled = false where id = " + versionA,
                "delete from flow_version where id = " + versionA,
                "insert into stage (flow_version_id, service_id, name) values (%d, %d, 's')"
                        .formatted(versionA, serviceId),
                "update stage set ttl_ms = 1 where id = " + from,
                "update stage set flow_version_id = %d where id = %d".formatted(versionA, stageOfDraft),
                "delete from stage where id = " + from,
                identifier(to),
                "update stage_identifier set request_matcher = 'false'",
                "delete from stage_identifier",
                "insert into stage_validator (stage_id) values (%d)".formatted(to),
                "update stage_validator set repeat_max = 5",
                "delete from stage_validator",
                connector(to, from),
                "delete from stage_connector")) {
            assertRejected(sql, "is finalized");
        }
    }

    @Test
    void whenVersionIsFinalizedWhileStageIsAdded_thenOneWaitsForTheOther() throws SQLException {
        try (Connection finalizing = dataSource.getConnection();
                Statement statement = finalizing.createStatement()) {
            finalizing.setAutoCommit(false);
            statement.execute("update flow_version set status = 'FINALIZED' where id = " + versionA);
            CompletableFuture<Void> adding = CompletableFuture.runAsync(() -> insertStage(versionA));
            waitForLock();
            finalizing.commit();

            assertThatThrownBy(adding::join).hasMessageContaining("is finalized");
        }
    }

    @Test
    void whenAudienceIsInAnotherSetting_thenItIsRejected() {
        finish(versionA);
        jdbc.sql(setting(versionA, "{team-a,team-b}")).update();
        jdbc.sql(setting(versionA, "{team-c}")).update();

        assertRejected(setting(versionA, "{team-b,team-d}"), ONE_SETTING);
        assertRejected(
                "update flow_setting_audience set audience_id = 'team-a' where audience_id = 'team-c'", ONE_SETTING);
        jdbc.sql(setting(versionA, "{team-a}", STAGING)).update();
    }

    @Test
    void whenAudienceIsAddedInTwoTransactions_thenTheSecondIsRejected() throws SQLException {
        finish(versionA);
        try (Connection first = dataSource.getConnection();
                Statement statement = first.createStatement()) {
            first.setAutoCommit(false);
            statement.execute(setting(versionA, "{team-a}"));
            CompletableFuture<Void> second = CompletableFuture.runAsync(
                    () -> jdbc.sql(setting(versionA, "{team-a,team-b}")).update());
            waitForLock();
            first.commit();

            assertThatThrownBy(second::join).hasMessageContaining(ONE_SETTING);
        }
    }

    @Test
    void whenSettingIsForAudiencesAndEveryone_thenItIsRejected() {
        finish(versionA);

        assertRejected(setting(versionA, "{team-a,\"\"}"), "not for both");
        jdbc.sql(setting(versionA, "{team-a,team-b}")).update();
        assertRejected(
                "update flow_setting_audience set audience_id = '' where audience_id = 'team-a'", "not for both");
    }

    @Test
    void whenSettingIsForNobody_thenItIsRejected() {
        finish(versionA);

        assertRejected(setting(versionA, "{}"), "is for nobody");
        jdbc.sql(setting(versionA, "{team-a,team-b}")).update();
        jdbc.sql("delete from flow_setting_audience where audience_id = 'team-a'")
                .update();
        assertRejected("delete from flow_setting_audience", "is for nobody");
        jdbc.sql("delete from flow_setting").update();
    }

    @Test
    void whenProductionIsSplitIntoAudiences_thenItIsRejected() {
        finish(versionA);

        assertRejected(setting(versionA, "{team-a}", PRODUCTION), "Production cannot be split");
        jdbc.sql(setting(versionA, WHOLE, PRODUCTION)).update();
        assertRejected("update flow_setting_audience set audience_id = 'team-a'", "Production cannot be split");
    }

    @Test
    void whenAudienceWouldFallBackToDraft_thenItIsRejected() {
        finish(versionA);
        jdbc.sql(setting(versionA, "{team-a}")).update();
        long draft = insert("insert into flow_version (flow_id, version) values (%d, 2) returning id".formatted(flowA));
        String update = "update flow_setting_audience set previous_version_id = %d, fallback_version_id = %d";
        String insert = """
                insert into flow_setting_audience (
                  setting_id, flow_id, environment_id, audience_id, previous_version_id, fallback_version_id)
                select setting_id, flow_id, environment_id, 'team-b', %d, %d from flow_setting_audience
                """;

        for (String sql : List.of(update, insert)) {
            assertRejected(sql.formatted(draft, versionA), "only fall back to a finalized version");
            assertRejected(sql.formatted(versionA, draft), "only fall back to a finalized version");
        }

        finish(draft);
        assertThat(jdbc.sql(insert.formatted(draft, versionA)).update()).isEqualTo(1);
        assertThat(jdbc.sql(update.formatted(versionA, draft)).update()).isEqualTo(2);
    }

    @Test
    void whenServiceIsRenamed_thenItIsRejected() {
        assertRejected("update service set name = 'other' where id = " + serviceId, "name of a service never changes");

        assertThat(jdbc.sql("update service set name = name, description = 'Bookings', status = 'INACTIVE'")
                        .update())
                .isEqualTo(1);
    }

    @Test
    void whenHistoryIsChanged_thenItIsRejected() {
        finish(versionA);
        jdbc.sql("""
                        insert into flow_publication (
                          flow_id, environment_id, setting_id, flow_version_id, audience_ids, enforcement_mode, enabled,
                          published_by)
                        values (?, 1, 1, ?, '{}', 'MONITOR', true, ?)
                        """).params(flowA, versionA, userId).update();

        assertRejected("update flow_publication set comment = 'x'", "never changes");
        assertRejected("delete from flow_publication", "never changes");
    }

    @Test
    void whenTableOfVersionsOrHistoryIsEmptied_thenItIsRejected() {
        for (String table : List.of(
                "stage",
                "stage_connector",
                "stage_identifier",
                "stage_validator",
                "flow_publication",
                "flow_version",
                "flow",
                "service")) {
            assertRejected("truncate " + table + " cascade", "is never emptied");
        }
    }

    @Test
    void whenArchivedFlowIsSwitchedOn_thenItIsRejected() {
        finish(versionA);
        jdbc.sql(setting(versionA, WHOLE)).update();
        String archive = "update flow set status = 'ARCHIVED' where id = " + flowA;
        jdbc.sql("update flow_setting set enabled = true").update();
        assertRejected(archive, "cannot be switched on");

        jdbc.sql("update flow_setting set enabled = false").update();
        jdbc.sql(archive).update();
        assertRejected("update flow_setting set enabled = true", "cannot be switched on");
    }

    @Test
    void whenLastSaveIsIncomplete_thenItIsRejected() {
        assertRejected("update flow_version set saved_edit_revision = 1");
        jdbc.sql("update flow_version set saved_edit_revision = 1, saved_by_session_id = gen_random_uuid()")
                .update();
    }

    @Test
    void whenServiceNameIsNotLowercaseSlug_thenItIsRejected() {
        assertRejected("insert into service (name, credential_rotation_grace_period_ms) values ('Booking', 0)");
    }

    @Test
    void whenEmailDiffersOnlyInCase_thenItIsRejected() {
        assertRejected(
                "insert into app_user (email, display_name, role) values ('SCHEMA@guardian.test', 'x', 'MEMBER')");
    }

    @Test
    void whenCredentialHasNoSecret_thenItIsRejected() {
        assertRejected(
                "insert into service_credential (service_id, environment_id) values (%d, 1)".formatted(serviceId));
    }

    @Test
    void whenSecondActiveCredentialIsAdded_thenItIsRejected() {
        String sql =
                "insert into service_credential (service_id, environment_id, secret_ciphertext) values (%d, 1, 'c')"
                        .formatted(serviceId);
        jdbc.sql(sql).update();

        assertRejected(sql);
    }

    private String setting(long versionId, String audienceIds) {
        return setting(versionId, audienceIds, DEVELOPMENT);
    }

    private String setting(long versionId, String audienceIds, long environmentId) {
        return """
                with setting as (
                  insert into flow_setting (
                    flow_id, environment_id, flow_version_id, enforcement_mode, enabled,
                    published_by, published_at, modified_by, modified_at, waiting_since, started_at)
                  values (%d, %d, %d, 'MONITOR', true, %d, now(), %d, now(), now(), now())
                  returning id, flow_id, environment_id)
                insert into flow_setting_audience (setting_id, flow_id, environment_id, audience_id)
                select id, flow_id, environment_id, unnest('%s'::varchar[]) from setting
                """.formatted(flowA, environmentId, versionId, userId, userId, audienceIds);
    }

    private void finish(long versionId) {
        jdbc.sql("update flow_version set status = 'FINALIZED' where id = ?")
                .param(versionId)
                .update();
    }

    private void waitForLock() {
        await().until(() -> insert("select count(*) from pg_stat_activity where wait_event_type = 'Lock'") > 0);
    }

    private long insertStage(long versionId) {
        return insert("insert into stage (flow_version_id, service_id, name) values (%d, %d, 's') returning id"
                .formatted(versionId, serviceId));
    }

    private String connector(long from, long to) {
        return "insert into stage_connector (from_stage_id, to_stage_id, flow_version_id) values (%d, %d, %d)"
                .formatted(from, to, versionA);
    }

    private static String identifier(long stage) {
        return "insert into stage_identifier (stage_id, request_matcher, resolution_policy) values (%d, 'true', 'INITIALIZE')"
                .formatted(stage);
    }

    private long insert(String sql) {
        return jdbc.sql(sql).query(Long.class).single();
    }

    private void assertRejected(String sql, String reason) {
        assertThatThrownBy(() -> jdbc.sql(sql).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(reason);
    }

    private void assertRejected(String sql) {
        assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataIntegrityViolationException.class);
    }
}
