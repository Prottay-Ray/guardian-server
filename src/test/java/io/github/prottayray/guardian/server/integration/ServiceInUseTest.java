package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ServiceInUseTest extends FlowIntegrationTest {

    @Test
    void whenPublishedFlowsUseTheService_thenOnlyActiveOnesAreNamed() {
        long active = publishFlow("Active", serviceId);
        long inactive = publishFlow("Inactive", serviceId);
        admin.patch("/api/v1/flows/" + inactive, Map.of("status", "INACTIVE"));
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

    private long publishFlow(String name, long service) {
        ApiClient.Response version = finalizeNewFlow(name, BookingFlow.graph(service));
        assertThat(publish(version).status()).isEqualTo(200);
        return version.json().path("flowId").asLong();
    }

    private ApiClient.Response deactivate() {
        return admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE"));
    }

    private void copyPublishedFlow(int copies) {
        jdbc.sql("insert into flow (name) select 'Copy ' || n from generate_series(1, ?) n")
                .param(copies)
                .update();
        jdbc.sql("""
                        insert into flow_version (flow_id, version, status)
                        select id, 1, 'FINALIZED' from flow where published_version_id is null
                        """).update();
        jdbc.sql("""
                        insert into stage (flow_version_id, service_id, name)
                        select v.id, ?, 'Stage' from flow_version v join flow f on f.id = v.flow_id
                        where f.published_version_id is null
                        """).param(serviceId).update();
        jdbc.sql("""
                        update flow f set published_version_id = v.id, published_at = now(), published_by = 1
                        from flow_version v where v.flow_id = f.id and f.published_version_id is null
                        """).update();
    }
}
