package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ServiceInUseTest extends FlowIntegrationTest {
    private long payments;

    @Test
    void whenPublishedFlowsUseTheService_thenOnlyThoseSwitchedOnAreNamed() {
        long active = publishFlow("Active", serviceId);
        long inactive = publishFlow("Inactive", serviceId);
        switchOff(inactive);
        publishFlow("Other service", createService("payments"));
        finalizeNewFlow("Not published", BookingFlow.graph(serviceId));

        ApiClient.Response rejected = deactivate();

        assertThat(rejected.status()).isEqualTo(409);
        assertThat(rejected.code()).isEqualTo("SERVICE_IN_USE");
        assertThat(rejected.json().path("flowCount").asLong()).isEqualTo(1);
        assertThat(rejected.json().path("flows").toString()).isEqualTo("[{\"id\":" + active + ",\"name\":\"Active\"}]");
    }

    @Test
    void whenManyFlowsUseTheService_thenListIsLimitedAndCountIsTotal() {
        publishFlow("Original", serviceId);
        copyPublishedFlow(24);

        JsonNode rejected = deactivate().json();

        assertThat(rejected.path("flows").size()).isEqualTo(20);
        assertThat(rejected.path("flows").get(0).path("name").asString()).isEqualTo("Original");
        assertThat(rejected.path("flowCount").asLong()).isEqualTo(25);
    }

    @Test
    void whenRunsOfEarlierVersionUseTheService_thenItOnlyGoesWhenThatIsMeant() {
        long flowId = replaceVersionWithoutTheService();
        String assignment = "/api/v1/projects/" + MAIN + "/services/" + serviceId;
        for (ApiClient.Response refused : List.of(deactivate(), admin.delete(assignment))) {
            assertThat(refused.status()).isEqualTo(409);
            assertThat(refused.code()).isEqualTo("SERVICE_STILL_DELIVERED");
            assertThat(refused.json().path("versionCount").asInt()).isEqualTo(1);
            JsonNode version = refused.json().path("versions").get(0);
            assertThat(version.path("flowId").asLong()).isEqualTo(flowId);
            assertThat(version.path("flowName").asString()).isEqualTo("Booking");
            assertThat(version.path("version").asInt()).isEqualTo(1);
            assertThat(version.path("environmentName").asString()).isEqualTo("Development");
            assertThat(Instant.parse(version.path("deliveredUntil").asString()))
                    .isBetween(
                            Instant.now().plus(Duration.ofDays(1)),
                            Instant.now().plus(Duration.ofDays(1)).plus(Duration.ofHours(1)));
        }
        assertThat(admin.delete(assignment + "?evenIfDelivered=true").status()).isEqualTo(204);
        ApiClient.Response deactivated =
                admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE", "evenIfDelivered", true));
        assertThat(deactivated.json().path("status").asString()).isEqualTo("INACTIVE");
    }

    @Test
    void whenServiceOnlyWasInEarlierVersion_thenGoingBackStillWorks() {
        long flowId = replaceVersionWithoutTheService();
        deactivate();
        long first = admin.get("/api/v1/flows/" + flowId + "/versions")
                .json()
                .path("items")
                .get(1)
                .path("id")
                .asLong();
        assertThat(change(flowId, setting(flowId, DEVELOPMENT), Map.of("versionId", first))
                        .status())
                .isEqualTo(200);
    }

    @Test
    void whenNoRunNeedsTheEarlierVersion_thenServiceCanGo() {
        long flowId = replaceVersionWithoutTheService();
        jdbc.sql("update flow_version_delivery set kept_until = now() - interval '1 second'")
                .update();
        assertThat(deactivate().status()).isEqualTo(200);
        assertThat(admin.patch("/api/v1/services/" + serviceId, Map.of("status", "ACTIVE"))
                        .status())
                .isEqualTo(200);
        jdbc.sql("update flow_version_delivery set kept_until = now() + interval '1 day'")
                .update();
        switchOff(flowId);
        assertThat(deactivate().status()).isEqualTo(200);
    }

    @Test
    void whenServiceIsEvenInThePublishedVersion_thenItNeverGoes() {
        publishFlow("Booking", serviceId);
        ApiClient.Response refused =
                admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE", "evenIfDelivered", true));
        assertThat(refused.code()).isEqualTo("SERVICE_IN_USE");
    }

    @Test
    void whenFlowMoves_thenServicesOfItsEarlierVersionsMustBeThereToo() {
        long flowId = replaceVersionWithoutTheService();
        long target = createProject("Payments");
        assign(payments, target);
        ApiClient.Response refused = admin.patch("/api/v1/flows/" + flowId, Map.of("projectId", target));
        assertThat(refused.code()).isEqualTo("SERVICE_NOT_IN_PROJECT");
        assertThat(refused.json().path("services").toString()).isEqualTo("[\"booking\"]");
        assign(serviceId, target);
        assertThat(admin.patch("/api/v1/flows/" + flowId, Map.of("projectId", target))
                        .status())
                .isEqualTo(200);
    }

    private long replaceVersionWithoutTheService() {
        payments = createService("payments");
        long flowId = publishFlow("Booking", serviceId);
        assertThat(publish(finalizeNextVersion(flowId, BookingFlow.graph(payments)))
                        .status())
                .isEqualTo(200);
        return flowId;
    }

    private long publishFlow(String name, long service) {
        ApiClient.Response version = finalizeNewFlow(name, BookingFlow.graph(service));
        assertThat(publish(version).status()).isEqualTo(201);
        return version.json().path("flowId").asLong();
    }

    private ApiClient.Response deactivate() {
        return admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE"));
    }

    private void copyPublishedFlow(int copies) {
        jdbc.sql("insert into flow (project_id, name) select 1, 'Copy ' || n from generate_series(1, ?) n")
                .param(copies)
                .update();
        jdbc.sql("""
                        insert into flow_version (flow_id, version, status)
                        select id, 1, 'DRAFT' from flow where name like 'Copy%'
                        """).update();
        jdbc.sql("""
                        insert into stage (flow_version_id, service_id, name)
                        select v.id, ?, 'Stage' from flow_version v join flow f on f.id = v.flow_id
                        where f.name like 'Copy%'
                        """).param(serviceId).update();
        jdbc.sql("update flow_version set status = 'FINALIZED' where status = 'DRAFT'")
                .update();
        jdbc.sql("""
                        with setting as (
                          insert into flow_setting (
                            flow_id, environment_id, flow_version_id, enforcement_mode, enabled,
                            published_by, published_at, modified_by, modified_at, waiting_since, started_at)
                          select f.id, 1, v.id, 'ENFORCE', true, 1, now(), 1, now(), now(), now()
                          from flow f join flow_version v on v.flow_id = f.id where f.name like 'Copy%'
                          returning id, flow_id, environment_id)
                        insert into flow_setting_audience (
                          setting_id, flow_id, environment_id, audience_id)
                        select id, flow_id, environment_id, '' from setting
                        """).update();
    }
}
