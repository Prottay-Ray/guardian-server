package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EnvironmentTest extends IntegrationTest {

    private static final String ENVIRONMENTS = "/api/v1/environments";

    private ApiClient admin;

    @BeforeEach
    void signIn() {
        admin = signedInAs("ADMIN");
    }

    @Test
    void whenStagingEnvironmentIsAdded_thenItIsListedBeforeProduction() {
        ApiClient.Response created =
                admin.post(ENVIRONMENTS, Map.of("name", "Load test", "description", "For performance tests"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.json().path("type").asString()).isEqualTo("STAGING");
        assertThat(names()).containsExactly("Development", "Staging", "Load test", "Production");
    }

    @Test
    void whenNameIsTaken_thenItIsRejectedIgnoringCase() {
        long id = create("QA");

        assertThat(admin.post(ENVIRONMENTS, Map.of("name", "production")).code())
                .isEqualTo("CONFLICT");
        assertThat(admin.patch(ENVIRONMENTS + "/" + id, Map.of("name", "STAGING"))
                        .code())
                .isEqualTo("CONFLICT");
        assertThat(admin.patch(ENVIRONMENTS + "/" + id, Map.of("name", "qa")).status())
                .isEqualTo(200);
    }

    @Test
    void whenEnvironmentIsFixed_thenOnlyItsDescriptionChanges() {
        for (long id : List.of(DEVELOPMENT, PRODUCTION)) {
            String path = ENVIRONMENTS + "/" + id;

            assertThat(admin.patch(path, Map.of("name", "Live")).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.patch(path, Map.of("status", "INACTIVE")).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.delete(path).code()).isEqualTo("ENVIRONMENT_FIXED");
            assertThat(admin.patch(path, Map.of("description", "Changed"))
                            .json()
                            .path("description")
                            .asString())
                    .isEqualTo("Changed");
        }
    }

    @Test
    void whenEnvironmentWasNeverUsed_thenItCanBeDeleted() {
        assertThat(admin.delete(ENVIRONMENTS + "/" + STAGING).status()).isEqualTo(204);

        assertThat(names()).containsExactly("Development", "Production");
    }

    @Test
    void whenEnvironmentHasCredentials_thenItCannotBeDeleted() {
        long serviceId = admin.post("/api/v1/services", Map.of("name", "booking"))
                .json()
                .path("id")
                .asLong();
        admin.post("/api/v1/services/" + serviceId + "/credentials", Map.of("environmentId", STAGING));

        assertThat(admin.delete(ENVIRONMENTS + "/" + STAGING).code()).isEqualTo("ENVIRONMENT_IN_USE");
    }

    private long create(String name) {
        return admin.post(ENVIRONMENTS, Map.of("name", name)).json().path("id").asLong();
    }

    private List<String> names() {
        return StreamSupport.stream(admin.get(ENVIRONMENTS).json().path("items").spliterator(), false)
                .map(environment -> environment.path("name").asString())
                .toList();
    }
}
