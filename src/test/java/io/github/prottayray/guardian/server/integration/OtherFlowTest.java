package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.requestdto.PublicationCheckRequest;
import io.github.prottayray.guardian.server.service.PublicationWarningService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.StatementCounter;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

class OtherFlowTest extends FlowIntegrationTest {

    private static final Caller ADMINISTRATOR = new Caller(1, 1, true);
    private static final int MANY_FLOWS = 20;
    private static final String ENFORCE = "&enforcementMode=ENFORCE";

    @Autowired
    private PublicationWarningService warnings;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private ApiClient.Response planned;
    private ApiClient.Response other;
    private long otherId;

    @BeforeEach
    void publishOtherFlow() {
        planned = finalizeNewFlow("Planned", graphWithSameStart("planned"));
        other = finalizeNewFlow("Pay for a booking", graphWithSameStart("other"));
        otherId = flowId(other);
        publish(other);
    }

    @Test
    void whenAnotherFlowChecksTheRequest_thenWarningNamesStageAndFlow() {
        assertThat(check(admin, ENFORCE)).singleElement().satisfies(warning -> {
            assertThat(warning.path("code").asString()).isEqualTo("REQUEST_IN_OTHER_FLOW");
            assertThat(warning.path("message").asString())
                    .isEqualTo("The flow \"Pay for a booking\" of the project \"Main\" already checks the request of "
                            + "\"Create booking\". Each flow checks the request for itself, so an enforced flow blocks "
                            + "users who have no run of it, also when they have one of the other flow");
            assertThat(warning.path("stageKey").asString()).isEqualTo(CREATE.toString());
            assertThat(warning.path("stageName").asString()).isEqualTo("Create booking");
            assertThat(warning.path("serviceName").asString()).isEqualTo("booking");
            assertThat(warning.path("instances").asInt()).isZero();
            assertThat(warning.path("otherFlow").toString())
                    .isEqualTo("{\"id\":%d,\"name\":\"Pay for a booking\",\"projectId\":%d,\"projectName\":\"Main\","
                                    .formatted(otherId, MAIN)
                            + "\"enforcementMode\":\"MONITOR\",\"visible\":true,\"managers\":[]}");
        });
    }

    @Test
    void whenAudienceIsLeftOutOfList_thenRequestIsRejected() {
        ApiClient.Response answer = admin.get("/api/v1/flows/" + flowId(planned) + "/environments/" + DEVELOPMENT
                + "/publication-check?versionId=" + planned.json().path("id").asLong() + "&audienceIds%5B1%5D=web");

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.code()).isEqualTo("INVALID_REQUEST");
    }

    @Test
    void whenEnvironmentDoesNotExist_thenNothingIsSaidAboutIt() {
        String environment = "/api/v1/flows/" + flowId(planned) + "/environments/999/";

        assertThat(admin.get(environment + "publication-check?versionId="
                                + planned.json().path("id").asLong())
                        .status())
                .isEqualTo(404);
        assertThat(admin.get(environment + "rollout").status()).isEqualTo(404);
    }

    @Test
    void whenOtherFlowChecksNothingThere_thenThereIsNoWarning() {
        assertThat(check(admin, "&enforcementMode=MONITOR")).hasSize(1);
        assertThat(check(admin, "&enforcementMode=CONTEXT_ONLY")).isEmpty();
        assertThat(check(admin, STAGING, "")).isEmpty();

        change(otherId, setting(otherId, DEVELOPMENT), Map.of("enforcementMode", "CONTEXT_ONLY"));
        assertThat(check(admin, ENFORCE)).isEmpty();

        change(otherId, setting(otherId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));
        assertThat(check(admin, ENFORCE)).hasSize(1);
        switchOff(otherId);
        assertThat(check(admin, ENFORCE)).isEmpty();
    }

    @Test
    void whenRequestBelongsToAnotherService_thenThereIsNoWarning() {
        publish(finalizeNextVersion(otherId, BookingFlow.graph(createService("payments"))));

        assertThat(check(admin, ENFORCE)).isEmpty();
    }

    @Test
    void whenAudiencesDiffer_thenOnlyThoseInCommonCount() {
        change(otherId, setting(otherId, DEVELOPMENT), Map.of("audienceIds", List.of("team-a")));

        assertThat(check(admin, ENFORCE)).hasSize(1);
        assertThat(check(admin, ENFORCE + "&audienceIds=team-a,team-b")).hasSize(1);
        assertThat(check(admin, ENFORCE + "&audienceIds=team-b")).isEmpty();
        publish(planned, DEVELOPMENT, "team-a");
        assertThat(check(admin, ENFORCE)).isEmpty();
    }

    @Test
    void whenOtherFlowHasSeveralSettings_thenItIsNamedOnceWithTheStricterMode() {
        change(otherId, setting(otherId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));
        publish(other, DEVELOPMENT, "team-a");

        assertThat(modes(ENFORCE)).containsExactly("ENFORCE");
        assertThat(modes(ENFORCE + "&audienceIds=team-a")).containsExactly("MONITOR");
        assertThat(modes(ENFORCE + "&audienceIds=team-a,team-b")).containsExactly("ENFORCE");
    }

    @Test
    void whenFlowsShareTheirRequests_thenThereIsNoWarningInTheSameProject() {
        planned = finalizeNextVersion(flowId(planned), BookingFlow.sharingRequests(graphWithSameStart("planned")));
        assertThat(check(admin, ENFORCE)).hasSize(1);

        publish(finalizeNextVersion(otherId, BookingFlow.sharingRequests(graphWithSameStart("other"))));
        assertThat(check(admin, ENFORCE)).isEmpty();

        moveOtherFlow();
        assertThat(check(admin, ENFORCE)).hasSize(1);
    }

    @Test
    void whenCallerCannotOpenTheOtherFlow_thenTheyLearnWhomToAsk() {
        long project = moveOtherFlow();
        for (String email : List.of("asha@guardian.test", "ben@guardian.test")) {
            jdbc.sql("insert into project_member (project_id, user_id, access_level) values (?, ?, 'MANAGER')")
                    .params(project, createUser(email, "MEMBER"))
                    .update();
        }
        jdbc.sql("update app_user set display_name = 'Asha Rao' where email = 'asha@guardian.test'")
                .update();
        jdbc.sql("update app_user set display_name = email where email = 'ben@guardian.test'")
                .update();

        assertThat(check(signedInAs("VIEWER"), ENFORCE))
                .singleElement()
                .satisfies(warning -> assertThat(warning.path("otherFlow").toString())
                        .contains("\"projectName\":\"Another\"", "\"visible\":false", "\"managers\":[\"Asha Rao\"]"));
    }

    @Test
    void whenCallerMayNotSeeTheService_thenTheyOnlyLearnThatThereIsOne() {
        moveOtherFlow();
        ApiClient.Response third = finalizeNewFlow("Third", graphWithSameStart("third"));
        publish(third);
        admin.patch("/api/v1/flows/" + flowId(third), Map.of("projectId", createProjectWithService("Hidden project")));
        assertThat(check(admin, ENFORCE)).hasSize(2);
        assertThat(admin.delete("/api/v1/projects/" + MAIN + "/services/" + serviceId)
                        .status())
                .isEqualTo(204);

        List<JsonNode> seen = check(signedInAs("VIEWER"), ENFORCE);

        assertThat(seen).singleElement().satisfies(warning -> {
            assertThat(warning.path("otherFlow").isNull()).isTrue();
            assertThat(warning.path("message").asString()).startsWith("Another flow already checks the request of ");
            assertThat(warning.toString()).doesNotContain("Pay for a booking", "Third", "Another\"", "Hidden project");
        });
    }

    @Test
    void whenAgentPublishes_thenItGetsTheWarning() {
        planned = finalizeNextVersion(flowId(planned), graphWithSameStart("planned"));

        JsonNode answer = agentOf(admin, Map.of())
                .call(
                        "publish_flow",
                        Map.of(
                                "flowId", flowId(planned),
                                "versionId", planned.json().path("id"),
                                "versionRevision", planned.json().path("revision"),
                                "environmentId", DEVELOPMENT,
                                "enforcementMode", "MONITOR"))
                .result();

        assertThat(answer.path("warnings").toString())
                .contains("REQUEST_IN_OTHER_FLOW", "\"name\":\"Pay for a booking\"");
    }

    @Test
    void whenThereAreManyFlows_thenQueryCountStaysTheSame() {
        assertThat(countStatements()).isPositive();
        long one = countStatements();

        for (int flow = 1; flow < MANY_FLOWS; flow++) {
            publish(finalizeNewFlow("Flow " + flow, graphWithSameStart("flow" + flow)));
        }

        assertThat(countStatements()).isEqualTo(one);
        assertThat(check(admin, ENFORCE)).hasSize(MANY_FLOWS);
    }

    private long moveOtherFlow() {
        long project = createProjectWithService("Another");
        assertThat(admin.patch("/api/v1/flows/" + otherId, Map.of("projectId", project))
                        .status())
                .isEqualTo(200);
        return project;
    }

    private long createProjectWithService(String name) {
        long project = createProject(name);
        assign(serviceId, project);
        return project;
    }

    private List<String> modes(String parameters) {
        return check(admin, parameters).stream()
                .map(warning ->
                        warning.path("otherFlow").path("enforcementMode").asString())
                .toList();
    }

    private List<JsonNode> check(ApiClient caller, String parameters) {
        return check(caller, DEVELOPMENT, parameters);
    }

    private List<JsonNode> check(ApiClient caller, long environmentId, String parameters) {
        ApiClient.Response answer = caller.get("/api/v1/flows/" + flowId(planned) + "/environments/" + environmentId
                + "/publication-check?versionId=" + planned.json().path("id").asLong() + parameters);
        assertThat(answer.status()).as(answer.json().toString()).isEqualTo(200);
        return answer.json().path("warnings").valueStream().toList();
    }

    private long countStatements() {
        return StatementCounter.count(
                entityManagerFactory,
                () -> warnings.check(
                        flowId(planned),
                        DEVELOPMENT,
                        new PublicationCheckRequest(planned.json().path("id").asLong(), null, EnforcementMode.ENFORCE),
                        ADMINISTRATOR));
    }

    private static long flowId(ApiClient.Response version) {
        return version.json().path("flowId").asLong();
    }

    private FlowGraph graphWithSameStart(String name) {
        FlowGraph graph = BookingFlow.graph(serviceId);
        for (var stage : graph.stages()) {
            if (!stage.stageKey().equals(CREATE)) {
                IdentifierSpec identifier = stage.identifier();
                ResolutionPolicy policy = identifier.resolutionPolicy();
                graph = BookingFlow.withStage(
                        graph,
                        stage.stageKey(),
                        current -> BookingFlow.withIdentifier(
                                current,
                                new IdentifierSpec(
                                        identifier.requestMatcher().replace("\"/", "\"/" + name + "/"),
                                        policy,
                                        identifier.lookupParams(),
                                        identifier.indexParams())));
            }
        }
        return graph;
    }
}
