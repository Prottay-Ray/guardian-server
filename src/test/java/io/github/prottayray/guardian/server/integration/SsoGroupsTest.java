package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IdentityProvider;
import io.github.prottayray.guardian.server.support.SsoIntegrationTest;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

@TestPropertySource(
        properties = {
            "guardian.sso.create-accounts=true",
            "guardian.sso.trust-emails=true",
            "guardian.sso.admin-group=" + IdentityProvider.ADMIN_GROUP
        })
class SsoGroupsTest extends SsoIntegrationTest {

    private final String email = "ravi-" + UUID.randomUUID() + "@guardian.test";

    @BeforeEach
    void keepWayIn() {
        createEmergencyAccount();
    }

    @Test
    void whenPersonIsNew_thenTheyGetAnAccountWithoutProjects() {
        IdentityProvider.createPerson(email, false);

        ApiClient ravi = signInWithSso(email);

        JsonNode me = ravi.get("/api/v1/auth/me").json();
        assertThat(me.path("displayName").asString()).isEqualTo("Asha Rao");
        assertThat(me.path("role").asString()).isEqualTo("MEMBER");
        assertThat(ravi.get("/api/v1/projects").json().path("items").size()).isZero();
        assertThat(jdbc.sql(
                                "select action || ' ' || coalesce(system_part, actor_type::text) from audit_event order by id")
                        .query(String.class)
                        .list())
                .containsExactly("USER_CREATED IDENTITY_PROVIDER", "SIGNED_IN PERSON");
    }

    @Test
    void whenGroupChanges_thenRoleFollowsAtTheNextSignIn() {
        String person = IdentityProvider.createPerson(email, true);
        IdentityProvider.addToAdmins(person);
        ApiClient admin = signInWithSso(email);
        assertThat(admin.get("/api/v1/users").status()).isEqualTo(200);

        IdentityProvider.removeFromAdmins(person);
        ApiClient member = signInWithSso(email);

        assertThat(member.get("/api/v1/users").status()).isEqualTo(403);
        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void whenGroupDecides_thenNobodyChangesRolesInGuardian() {
        ApiClient emergency = signIn("emergency@guardian.test");
        long id = createUser(email, "MEMBER");
        Map<String, Object> admin =
                new HashMap<>(Map.of("email", "x@guardian.test", "displayName", "X", "role", "ADMIN"));

        assertThat(emergency
                        .patch("/api/v1/users/" + id, Map.of("role", "ADMIN"))
                        .code())
                .isEqualTo("ROLES_MANAGED");
        assertThat(emergency.post("/api/v1/users", admin).code()).isEqualTo("ROLES_MANAGED");

        admin.put("emergency", true);
        assertThat(emergency.post("/api/v1/users", admin).status()).isEqualTo(201);
    }

    @Test
    void whenGroupDecides_thenConsoleLearnsIt() {
        JsonNode options = anonymous().get("/api/v1/auth/options").json();

        assertThat(options.path("rolesManaged").asBoolean()).isTrue();
    }
}
