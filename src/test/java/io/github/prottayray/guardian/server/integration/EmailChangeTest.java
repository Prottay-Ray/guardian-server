package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

class EmailChangeTest extends FlowIntegrationTest {

    private static final String OLD = "asha@guardian.test";
    private static final String NEW = "asha.b@guardian.test";

    private long userId;
    private String user;

    @BeforeEach
    void createAccount() {
        userId = createUser(OLD, "MEMBER");
        user = "/api/v1/users/" + userId;
    }

    @Test
    void whenAddressChanges_thenPersonSignsInWithTheNewOneAndTheSamePassword() {
        ApiClient.Response changed = changeTo(NEW);

        assertThat(changed.status()).as(changed.text()).isEqualTo(200);
        assertThat(changed.json().path("email").asString()).isEqualTo(NEW);
        assertThat(anonymous().login(OLD, PASSWORD).status()).isEqualTo(401);
        JsonNode me = signIn(NEW).get("/api/v1/auth/me").json();
        assertThat(me.path("id").asLong()).isEqualTo(userId);
    }

    @Test
    void whenAddressChanges_thenSessionsTokensAndLinksEnd() {
        ApiClient asha = signIn(OLD);
        AgentClient agent = agentOf(asha, Map.of());
        PasswordLinkClient link = newLink();
        assertThat(agent.call("find_flows", Map.of()).failed()).isFalse();

        changeTo(NEW);

        assertThat(asha.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(admin.get("/api/v1/agent-tokens/all?userId=" + userId)
                        .json()
                        .path("items")
                        .path(0)
                        .path("status")
                        .asString())
                .isEqualTo("ACCOUNT_CHANGED");
        assertThat(link.isUsable()).isFalse();
        assertThat(link.setPassword().code()).isEqualTo("INVALID_PASSWORD_TOKEN");
    }

    @Test
    void whenInvitedPersonGetsNewAddress_thenOldLinkIsUseless() {
        jdbc.sql("update app_user set status = 'INVITED', password_hash = null where id = ?")
                .param(userId)
                .update();
        PasswordLinkClient sentToOldAddress = newLink();

        assertThat(changeTo(NEW).json().path("status").asString()).isEqualTo("INVITED");

        assertThat(sentToOldAddress.setPassword().status()).isEqualTo(400);
        assertThat(newLink().setPassword().status()).isEqualTo(204);
        assertThat(anonymous().login(NEW, PasswordLinkClient.NEW_PASSWORD).status())
                .isEqualTo(204);
    }

    @Test
    void whenAddressChanges_thenAuditLogSaysSoWithoutTheAddresses() {
        changeTo(NEW);

        JsonNode event = admin.get("/api/v1/audit-events?action=USER_UPDATED")
                .json()
                .path("items")
                .path(0);
        assertThat(event.path("objectId").asLong()).isEqualTo(userId);
        assertThat(event.path("changes")).singleElement().satisfies(change -> {
            assertThat(change.path("field").asString()).isEqualTo("email");
            assertThat(change.path("before").isNull()).isTrue();
            assertThat(change.path("after").isNull()).isTrue();
        });
        assertThat(jdbc.sql("select count(*) from audit_event where changes::text like '%@%'")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void whenAddressIsTheSame_thenNothingEnds() {
        ApiClient asha = signIn(OLD);
        forgetPasswordConfirmations();

        assertThat(admin.patch(user, Map.of("email", OLD, "displayName", "Asha"))
                        .status())
                .isEqualTo(200);

        assertThat(asha.get("/api/v1/auth/me").json().path("displayName").asString())
                .isEqualTo("Asha");
    }

    @Test
    void whenOnlyTheCaseChanges_thenAddressIsNotTaken() {
        assertThat(changeTo("Asha@guardian.test").json().path("email").asString())
                .isEqualTo("Asha@guardian.test");
    }

    @Test
    void whenPasswordWasNotConfirmedRecently_thenAddressStays() {
        forgetPasswordConfirmations();

        assertThat(changeTo(NEW).code()).isEqualTo("REAUTHENTICATION_REQUIRED");

        assertThat(emailOf(userId)).isEqualTo(OLD);
    }

    @Test
    void whenAnotherAccountHasTheAddress_thenChangeIsRefused() {
        createUser(NEW, "MEMBER");

        ApiClient.Response refused = changeTo(NEW.toUpperCase());

        assertThat(refused.code()).isEqualTo("CONFLICT");
        assertThat(refused.json().path("detail").asString()).isEqualTo("The email is already in use");
        assertThat(emailOf(userId)).isEqualTo(OLD);
    }

    @Test
    void whenTwoAccountsGetTheSameAddressAtOnce_thenOnlyOneHasIt() {
        String other = "/api/v1/users/" + createUser("bela@guardian.test", "MEMBER");

        List<CompletableFuture<Integer>> changes = List.of(
                CompletableFuture.supplyAsync(() -> changeTo(NEW).status()),
                CompletableFuture.supplyAsync(
                        () -> admin.patch(other, Map.of("email", NEW)).status()));

        assertThat(changes.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void whenAccountIsLinked_thenItsAddressFollowsTheProvider() {
        jdbc.sql("""
                        update app_user set issuer = 'https://id.test', subject = 'asha', password_hash = null where id = ?
                        """).param(userId).update();

        ApiClient.Response refused = admin.patch(user, Map.of("email", NEW, "displayName", "Asha"));

        assertThat(refused.code()).isEqualTo("CONFLICT");
        assertThat(refused.json().path("detail").asString()).contains("linked to the identity provider");
        assertThat(emailOf(userId)).isEqualTo(OLD);
        assertThat(admin.get(user).json().path("displayName").asString()).isEqualTo(OLD);
    }

    @Test
    void whenAdministratorsChangeTheirOwn_thenTheySignInAgain() {
        long adminId = admin.get("/api/v1/auth/me").json().path("id").asLong();

        assertThat(admin.patch("/api/v1/users/" + adminId, Map.of("email", NEW)).status())
                .isEqualTo(200);

        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(signIn(NEW).get("/api/v1/auth/me").json().path("role").asString())
                .isEqualTo("ADMIN");
    }

    @Test
    void whenPersonIsNoAdministrator_thenTheyCannotChangeEvenTheirOwn() {
        assertThat(signIn(OLD).patch(user, Map.of("email", NEW)).status()).isEqualTo(403);
        assertThat(emailOf(userId)).isEqualTo(OLD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "nope", "two@guardian.test, three@guardian.test"})
    void whenAddressIsNotValid_thenRequestIsRefused(String email) {
        ApiClient.Response refused = changeTo(email);

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.json().path("errors").path(0).path("field").asString())
                .isEqualTo("email");
    }

    private ApiClient.Response changeTo(String email) {
        return admin.patch(user, Map.of("email", email));
    }

    private PasswordLinkClient newLink() {
        return PasswordLinkClient.of(
                anonymous(), admin.post(user + "/password-link", null).json());
    }

    private String emailOf(long id) {
        return jdbc.sql("select email from app_user where id = ?")
                .param(id)
                .query(String.class)
                .single();
    }
}
