package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ActorNameTest extends FlowIntegrationTest {

    private static final String ADMIN_NAME = "Ada Admin";

    @BeforeEach
    void nameAdmin() {
        jdbc.sql("update app_user set display_name = ?").param(ADMIN_NAME).update();
    }

    @Test
    void whenViewerReadsFlows_thenActorsAreNamedWithoutTheirEmail() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version);
        String flow = "/api/v1/flows/" + version.json().path("flowId").asLong();
        ApiClient viewer = signedInAs("VIEWER");

        JsonNode flowJson = viewer.get(flow).json();
        JsonNode versions = viewer.get(flow + "/versions").json();
        JsonNode publications = viewer.get(flow + "/publications").json();

        assertThat(flowJson.path("publishedByName").asString()).isEqualTo(ADMIN_NAME);
        assertThat(versions.path("items").get(0).path("createdByName").asString())
                .isEqualTo(ADMIN_NAME);
        assertThat(versions.path("items").get(0).path("modifiedByName").asString())
                .isEqualTo(ADMIN_NAME);
        assertThat(publications.path("items").get(0).path("publishedByName").asString())
                .isEqualTo(ADMIN_NAME);
        assertThat(flowJson + "" + versions + publications).doesNotContain("@guardian.test");
    }

    @Test
    void whenVersionIsSaved_thenResponseNamesItsActors() {
        String session = openNewFlow("Booking");

        JsonNode saved = save(session, 0).json();

        assertThat(saved.path("createdByName").asString()).isEqualTo(ADMIN_NAME);
        assertThat(saved.path("modifiedByName").asString()).isEqualTo(ADMIN_NAME);
    }

    @Test
    void whenCredentialIsRevoked_thenBothActorsAreNamed() {
        String credentials = "/api/v1/services/" + serviceId + "/credentials";
        long id = admin.post(credentials, null).json().path("credentialId").asLong();
        JsonNode active = admin.get(credentials).json().path("items").get(0);

        JsonNode revoked = admin.post(credentials + "/" + id + "/revoke", null).json();

        assertThat(active.path("createdByName").asString()).isEqualTo(ADMIN_NAME);
        assertThat(active.path("revokedByName").isNull()).isTrue();
        assertThat(revoked.path("revokedByName").asString()).isEqualTo(ADMIN_NAME);
    }

    @Test
    void whenActorIsUnknown_thenNameIsNull() {
        long flowId = save(openNewFlow("Booking"), 0).json().path("flowId").asLong();
        jdbc.sql("update flow_version set created_by = null, modified_by = null")
                .update();

        JsonNode version = admin.get("/api/v1/flows/" + flowId + "/versions")
                .json()
                .path("items")
                .get(0);

        assertThat(version.path("createdBy").isNull()).isTrue();
        assertThat(version.path("createdByName").isNull()).isTrue();
        assertThat(version.path("modifiedByName").isNull()).isTrue();
        assertThat(admin.get("/api/v1/flows/" + flowId)
                        .json()
                        .path("publishedByName")
                        .isNull())
                .isTrue();
    }
}
