package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.responsedto.ServiceFlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceUsageResponse;
import io.github.prottayray.guardian.server.service.ServiceOverviewService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.Outage;
import io.github.prottayray.guardian.server.support.RedisServer;
import io.github.prottayray.guardian.server.support.SdkClient;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// Whether the service that asks blocks its requests as the settings say.
class ServiceUsageTest extends FlowIntegrationTest {

    private static final Caller ADMINISTRATOR = new Caller(1, 1, true);
    private static final int MANY_FLOWS = 50;

    @Autowired
    private ServiceOverviewService overview;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private ApiClient.Response version;
    private long flowId;
    private ApiClient.Response credential;

    @BeforeEach
    void publishFlow() {
        version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = version.json().path("flowId").asLong();
        publish(version);
        credential = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT);
    }

    @Test
    void whenServiceOnlyMonitors_thenOnlyEnforcedSettingsOfTheseInstancesSaySo() {
        publish(version, DEVELOPMENT, "team-a");
        publish(version, STAGING);
        for (String audience : List.of("team-a", "")) {
            enforce(DEVELOPMENT, audience);
        }
        enforce(STAGING, "");
        report(null, "instance-1", version, true);
        report("team-a", "instance-2", version, false);

        assertThat(monitored())
                .containsOnly(Map.entry("1[]", true), Map.entry("1[team-a]", false), Map.entry("2[]", false));

        report("team-a", "instance-2", version, true);
        report(null, "instance-1", version, false);
        assertThat(monitored()).containsEntry("1[]", false).containsEntry("1[team-a]", true);

        change(flowId, setting(flowId, DEVELOPMENT, "team-a"), Map.of("enforcementMode", "MONITOR"));
        assertThat(monitored()).containsEntry("1[team-a]", false);
    }

    // The audience uses a setting that has nothing to do with the service, so it says nothing about the other one.
    @Test
    void whenAudienceHasSettingWithoutTheService_thenItsInstanceDoesNotCount() {
        enforce(DEVELOPMENT, "");
        report("team-b", "instance-1", version, true);
        assertThat(monitored()).containsEntry("1[]", true);

        publish(finalizeNextVersion(flowId, BookingFlow.graph(createService("payments"))), DEVELOPMENT, "team-b");

        assertThat(monitored()).containsEntry("1[]", false);
    }

    @Test
    void whenCallerCannotOpenTheFlow_thenTheyStillSeeIt() {
        enforce(DEVELOPMENT, "");
        report(null, "instance-1", version, true);
        long other = createProject("Another");
        assign(serviceId, other);
        admin.patch("/api/v1/flows/" + flowId, Map.of("projectId", other));

        String seen = signedInAs("VIEWER")
                .get("/api/v1/services/" + serviceId + "/usage")
                .json()
                .path("projects")
                .get(0)
                .path("flows")
                .get(0)
                .toString();

        assertThat(seen).contains("\"visible\":false", "\"monitoredByService\":true");
    }

    // The session of a person is in Redis too, so this is about an outage that begins after it was read.
    @Test
    void whenRedisDoesNotAnswer_thenFlowsAreThereAndNothingIsKnown() {
        enforce(DEVELOPMENT, "");
        report(null, "instance-1", version, true);
        assertThat(monitored()).containsEntry("1[]", true);

        Map<String, Boolean> without = Outage.of(RedisServer.container(), this::monitored);

        assertThat(without).containsOnly(Map.entry("1[]", false));
    }

    @Test
    void whenThereAreManyFlows_thenQueryCountStaysTheSame() {
        assertThat(countStatements()).isPositive();
        long nothingEnforced = countStatements();
        enforce(DEVELOPMENT, "");
        report(null, "instance-1", version, true);
        long one = countStatements();
        assertThat(one).isEqualTo(nothingEnforced + 1);

        for (int flow = 1; flow < MANY_FLOWS; flow++) {
            ApiClient.Response next = finalizeNewFlow("Flow " + flow, BookingFlow.graph(serviceId));
            publish(next);
            long id = next.json().path("flowId").asLong();
            change(id, setting(id, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));
        }

        assertThat(countStatements()).isEqualTo(one);
        assertThat(overview.findUsage(serviceId, ADMINISTRATOR)
                        .projects()
                        .get(0)
                        .flows())
                .hasSize(MANY_FLOWS);
    }

    private void enforce(long environmentId, String audienceId) {
        String[] audiences = audienceId.isEmpty() ? new String[0] : new String[] {audienceId};
        change(flowId, setting(flowId, environmentId, audiences), Map.of("enforcementMode", "ENFORCE"));
    }

    // By environment and audiences.
    private Map<String, Boolean> monitored() {
        ServiceUsageResponse usage = overview.findUsage(serviceId, ADMINISTRATOR);
        return usage.projects().get(0).flows().get(0).settings().stream()
                .collect(Collectors.toMap(
                        setting ->
                                setting.environmentId() + setting.audienceIds().toString(),
                        ServiceFlowSettingResponse::monitoredByService));
    }

    private void report(String audienceId, String instance, ApiClient.Response reported, boolean monitors) {
        SdkClient sdk = new SdkClient(anonymous(), credential, audienceId).as(instance);
        sdk.pull(null);
        String body = """
                {"serverSideStorage":"REDIS","versions":[{"flowVersionId":"%s","monitoredByService":%s}]}""".formatted(randomId(reported), monitors);
        assertThat(sdk.report(body).status()).isEqualTo(204);
    }

    private long countStatements() {
        Statistics statistics =
                entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        overview.findUsage(serviceId, ADMINISTRATOR);
        long statements = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        return statements;
    }
}
