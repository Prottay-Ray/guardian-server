package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class SchemaMigrationTest extends IntegrationTest {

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
        flowA = insert("insert into flow (name) values ('A') returning id");
        flowB = insert("insert into flow (name) values ('B') returning id");
        versionA = insert("insert into flow_version (flow_id, version) values (%d, 1) returning id".formatted(flowA));
        versionB = insert("insert into flow_version (flow_id, version) values (%d, 1) returning id".formatted(flowB));
    }

    @Test
    void whenPublishedVersionBelongsToAnotherFlow_thenPointerIsRejected() {
        assertRejected(
                "update flow set published_version_id = %d, published_at = now(), published_by = %d where id = %d"
                        .formatted(versionB, userId, flowA));
    }

    @Test
    void whenPublicationReferencesAnotherFlowsVersion_thenItIsRejected() {
        assertRejected("insert into flow_publication (flow_id, flow_version_id, published_by) values (%d, %d, %d)"
                .formatted(flowA, versionB, userId));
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
    void whenServiceNameIsNotLowercaseSlug_thenItIsRejected() {
        assertRejected("insert into service (name, credential_rotation_grace_period_ms) values ('Booking', 0)");
    }

    @Test
    void whenEmailDiffersOnlyInCase_thenItIsRejected() {
        assertRejected(
                "insert into app_user (email, display_name, role) values ('SCHEMA@guardian.test', 'x', 'VIEWER')");
    }

    @Test
    void whenHmacCredentialHasNoSecretMaterial_thenItIsRejected() {
        assertRejected("insert into service_credential (service_id, type) values (%d, 'HMAC')".formatted(serviceId));
    }

    @Test
    void whenHmacCredentialHasReferenceAndCiphertext_thenItIsRejected() {
        assertRejected(
                "insert into service_credential (service_id, type, secret_reference, secret_ciphertext) values (%d, 'HMAC', 'r', 'c')"
                        .formatted(serviceId));
    }

    @Test
    void whenSecondActiveCredentialIsAdded_thenItIsRejected() {
        String sql = "insert into service_credential (service_id, type, secret_ciphertext) values (%d, 'HMAC', 'c')"
                .formatted(serviceId);
        jdbc.sql(sql).update();

        assertRejected(sql);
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

    private void assertRejected(String sql) {
        assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataIntegrityViolationException.class);
    }
}
