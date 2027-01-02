package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.prottayray.guardian.server.repository.SsoLogoutRepository;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IdentityProvider;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import io.github.prottayray.guardian.server.support.SsoIntegrationTest;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.testcontainers.Testcontainers;
import tools.jackson.databind.JsonNode;

class SsoTest extends SsoIntegrationTest {

    @Autowired
    private SsoLogoutRepository logouts;

    private final String email = "asha-" + UUID.randomUUID() + "@guardian.test";
    private final IdentityProvider.Browser browser = new IdentityProvider.Browser();

    @LocalServerPort
    private int port;

    @BeforeEach
    void keepWayIn() {
        createEmergencyAccount();
    }

    @Test
    void whenInvitedPersonSignsIn_thenAccountIsLinkedAndActive() {
        ApiClient admin = signIn("emergency@guardian.test");
        ApiClient.Response invited =
                admin.post("/api/v1/users", Map.of("email", email, "displayName", "Asha", "role", "MEMBER"));
        assertThat(invited.json().path("passwordLink").isNull()).isTrue();
        IdentityProvider.createPerson(email.toUpperCase(), true);

        ApiClient asha = signInWithSso(email);

        JsonNode me = asha.get("/api/v1/auth/me").json();
        assertThat(me.path("id").asLong()).isEqualTo(invited.json().path("id").asLong());
        assertThat(me.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(me.path("linked").asBoolean()).isTrue();
        assertThat(actions()).endsWith("USER_CREATED", "USER_LINKED", "SIGNED_IN");
    }

    @Test
    void whenPersonHadPassword_thenItStopsWorkingAndOldSessionsEnd() {
        long id = createUser(email, "MEMBER");
        ApiClient old = signInWithPasswordOf(id);
        IdentityProvider.createPerson(email, true);

        signInWithSso(email);

        assertThat(old.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(anonymous().login(email, PASSWORD).code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(count("password_hash is not null and id = " + id)).isZero();
    }

    @Test
    void whenAddressChangesAtTheProvider_thenTheAccountStaysAndFollows() {
        long id = createUser(email, "MEMBER");
        String person = IdentityProvider.createPerson(email, true);
        signInWithSso(email);

        IdentityProvider.changeEmail(person, "new-" + email, true);
        ApiClient asha = signInWithSso("new-" + email);

        assertThat(asha.get("/api/v1/auth/me").json().path("id").asLong()).isEqualTo(id);
        assertThat(asha.get("/api/v1/auth/me").json().path("email").asString()).isEqualTo("new-" + email);
        assertThat(actions()).endsWith("USER_LINKED", "SIGNED_IN", "USER_UPDATED", "SIGNED_IN");
    }

    @Test
    void whenNewAddressIsNotVerifiedOrTaken_thenTheAccountKeepsTheOld() {
        long id = createUser(email, "MEMBER");
        createUser("taken-" + email, "MEMBER");
        String person = IdentityProvider.createPerson(email, true);
        signInWithSso(email);

        for (boolean isVerified : List.of(false, true)) {
            IdentityProvider.changeEmail(person, "taken-" + email, isVerified);
            assertThat(signInWithSso("taken-" + email)
                            .get("/api/v1/auth/me")
                            .json()
                            .path("id")
                            .asLong())
                    .isEqualTo(id);
        }
        assertThat(count("id = %d and email = '%s'".formatted(id, email))).isEqualTo(1);
    }

    @Test
    void whenSomebodyElseGetsTheAddress_thenTheyDoNotGetTheAccount() {
        createUser(email, "MEMBER");
        String person = IdentityProvider.createPerson(email, true);
        signInWithSso(email);
        IdentityProvider.changeEmail(person, "former-" + email, true);
        IdentityProvider.createPerson(email, true);

        assertThat(goThrough(anonymous(), browser, email, "")).isEqualTo(refused("ACCOUNT_IN_USE"));
    }

    @Test
    void whenAddressIsNotVerified_thenNothingIsLinked() {
        createUser(email, "ADMIN");
        IdentityProvider.createPerson(email, false);

        ApiClient client = anonymous();

        assertThat(goThrough(client, browser, email, "")).isEqualTo(refused("EMAIL_NOT_VERIFIED"));
        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(count("subject is not null")).isZero();
        assertThat(actions()).endsWith("SIGN_IN_FAILED");
    }

    @Test
    void whenPersonHasNoAccount_thenTheyAreRefused() {
        IdentityProvider.createPerson(email, true);

        assertThat(goThrough(anonymous(), browser, email, "")).isEqualTo(refused("ACCOUNT_UNKNOWN"));
        assertThat(count("email = '%s'".formatted(email))).isZero();
    }

    @ParameterizedTest
    @CsvSource({
        "status = 'INACTIVE', ACCOUNT_INACTIVE",
        "role = 'ADMIN', EMERGENCY_ACCOUNT_NEEDED",
    })
    void whenAccountCannotBeUsed_thenReasonIsGiven(String change, String problem) {
        jdbc.sql("update app_user set emergency = false").update();
        createUser(email, "MEMBER");
        jdbc.sql("update app_user set " + change + " where email = ?")
                .param(email)
                .update();
        IdentityProvider.createPerson(email, true);

        assertThat(goThrough(anonymous(), browser, email, "")).isEqualTo(refused(problem));
        assertThat(count("subject is not null")).isZero();
    }

    @Test
    void whenEmergencyAccountHasAnAddressAtTheProvider_thenItIsNotLinked() {
        createUser(email, "ADMIN");
        jdbc.sql("update app_user set emergency = true").update();
        IdentityProvider.createPerson(email, true);

        assertThat(goThrough(anonymous(), browser, email, "")).isEqualTo(refused("EMERGENCY_ACCOUNT"));
    }

    @Test
    void whenAccountIsDeactivated_thenSessionEndsAndSignInFails() {
        long id = createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);
        ApiClient asha = signInWithSso(email);

        signIn("emergency@guardian.test").patch("/api/v1/users/" + id, Map.of("status", "INACTIVE"));

        assertThat(asha.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(goThrough(anonymous(), browser, email, "")).isEqualTo(refused("ACCOUNT_INACTIVE"));
    }

    @Test
    void whenBrowserIsSentToTheProvider_thenRequestIsProtected() {
        String address = location(anonymous().get(START));

        assertThat(address)
                .startsWith(IdentityProvider.issuer())
                .contains("code_challenge_method=S256", "code_challenge=", "state=", "nonce=")
                .contains("redirect_uri=https://console.test/api/v1/auth/sso/callback")
                .doesNotContain(IdentityProvider.CLIENT_SECRET);
    }

    @Test
    void whenAnswerBelongsToAnotherBrowser_thenItIsRefused() {
        createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);
        URI stolen = browser.signIn(location(anonymous().get(START)), email);
        ApiClient other = anonymous();
        other.get(START);

        assertThat(comeBack(other, stolen)).isEqualTo(refused("PROVIDER_FAILED"));
        assertThat(comeBack(anonymous(), stolen)).isEqualTo(refused("PROVIDER_FAILED"));
        assertThat(other.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void whenProviderRefuses_thenReasonIsGiven() {
        ApiClient client = anonymous();
        String state = location(client.get(START + "?returnTo=/flows/7")).replaceFirst(".*[?&]state=([^&]+).*", "$1");

        assertThat(location(client.get(START + "/callback?error=access_denied&state=" + state)))
                .isEqualTo(CONSOLE + "/sign-in?error=PROVIDER_REFUSED&to=%2Fflows%2F7");
    }

    @ParameterizedTest
    @CsvSource({
        "/flows/7?tab=rules%26x, /flows/7?tab=rules&x",
        "//evil.test, /",
        "https://evil.test, /",
        ".evil.test, /",
        "/%5Cevil.test, /",
        "/a%0D%0AX-Evil:1, /"
    })
    void whenBrowserComesBack_thenItOnlyGoesToTheConsole(String returnTo, String expected) {
        createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);

        assertThat(goThrough(anonymous(), browser, email, "?returnTo=" + returnTo))
                .isEqualTo(CONSOLE + expected);
    }

    @Test
    void whenSessionStarts_thenItKeepsNothingOfTheProviderButIds() {
        createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);
        signInWithSso(email);

        String stored = redis.keys("spring:session:sessions:*").stream()
                .map(key -> redis.opsForHash().entries(key).toString())
                .reduce("", String::concat);

        assertThat(stored).contains("guardian.sso.subject").doesNotContain("eyJ", email, "Rao", "OidcIdToken");
    }

    @Test
    void whenSensitiveChangeNeedsConfirmation_thenProviderAsksAgain() {
        createUser(email, "ADMIN");
        IdentityProvider.createPerson(email, true);
        ApiClient admin = anonymous();
        goThrough(admin, browser, email, "");
        admin.get("/api/v1/auth/csrf");
        forgetPasswordConfirmations();
        assertThat(addAdmin(admin).code()).isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(admin.post("/api/v1/auth/reauthenticate", Map.of("password", PASSWORD))
                        .code())
                .isEqualTo("SSO_ENABLED");

        assertThat(browser.isAskedForPassword(location(admin.get(START)))).isFalse();
        assertThat(browser.isAskedForPassword(location(admin.get(START + "?confirm=true"))))
                .isTrue();
        assertThat(goThrough(admin, browser, email, "?confirm=true&returnTo=/users"))
                .isEqualTo(CONSOLE + "/users");

        admin.get("/api/v1/auth/csrf");
        assertThat(addAdmin(admin).status()).isEqualTo(201);
        assertThat(actions()).filteredOn("SIGNED_IN"::equals).hasSize(1);
    }

    @Test
    void whenAnotherPersonConfirms_thenNothingChanges() {
        createUser(email, "ADMIN");
        createUser("other-" + email, "MEMBER");
        IdentityProvider.createPerson(email, true);
        IdentityProvider.createPerson("other-" + email, true);
        ApiClient admin = signInWithSso(email);
        forgetPasswordConfirmations();

        assertThat(goThrough(admin, browser, "other-" + email, "?confirm=true")).isEqualTo(refused("OTHER_PERSON"));

        assertThat(admin.get("/api/v1/auth/me").json().path("email").asString()).isEqualTo(email);
        assertThat(addAdmin(admin).code()).isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(count("subject is not null")).isEqualTo(1);
    }

    @Test
    void whenEmergencyAccountSignsIn_thenPasswordWorksAndAuditLogShowsIt() {
        ApiClient emergency = signIn("emergency@guardian.test");

        assertThat(emergency.get("/api/v1/auth/me").json().path("emergency").asBoolean())
                .isTrue();
        assertThat(actions()).containsExactly("EMERGENCY_SIGNED_IN");
        assertThat(addAdmin(emergency).status()).isEqualTo(201);
    }

    @Test
    void whenThereIsNoEmergencyAccount_thenAdministratorsKeepTheirPasswords() {
        jdbc.sql("update app_user set emergency = false").update();
        createUser(email, "MEMBER");

        ApiClient admin = signIn("emergency@guardian.test");
        long id = admin.get("/api/v1/auth/me").json().path("id").asLong();

        assertThat(anonymous().login(email, PASSWORD).code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(admin.patch("/api/v1/users/" + id, Map.of("emergency", true)).status())
                .isEqualTo(200);
        createUser("other-" + email, "ADMIN");
        assertThat(anonymous().login("other-" + email, PASSWORD).code()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void whenEmergencyAccountIsTheLast_thenItCannotBeLost() {
        createUser(email, "ADMIN");
        ApiClient emergency = signIn("emergency@guardian.test");
        String self = "/api/v1/users/"
                + emergency.get("/api/v1/auth/me").json().path("id").asLong();

        for (Map<String, ?> change : List.of(
                Map.of("emergency", false),
                Map.of("status", "INACTIVE"),
                Map.of("role", "MEMBER", "emergency", false))) {
            assertThat(emergency.patch(self, change).code()).isEqualTo("LAST_EMERGENCY_ACCOUNT");
        }
        assertThat(emergency.patch(self, Map.of("role", "MEMBER")).code()).isEqualTo("INVALID_REQUEST");
    }

    @Test
    void whenThereIsAnotherEmergencyAccount_thenOneCanBeGivenUp() {
        long id = createUser(email, "ADMIN");
        jdbc.sql("update app_user set emergency = true where id = ?").param(id).update();

        assertThat(signIn("emergency@guardian.test")
                        .patch("/api/v1/users/" + id, Map.of("emergency", false))
                        .status())
                .isEqualTo(200);
    }

    @Test
    void whenAccountIsLinked_thenItCannotBeForEmergencies() {
        long id = createUser(email, "ADMIN");
        IdentityProvider.createPerson(email, true);
        signInWithSso(email);

        assertThat(signIn("emergency@guardian.test")
                        .patch("/api/v1/users/" + id, Map.of("emergency", true))
                        .code())
                .isEqualTo("CONFLICT");
    }

    @Test
    void whenAdministratorCreatesPasswordLink_thenOnlyAnEmergencyAccountGetsOne() {
        long id = createUser(email, "ADMIN");
        ApiClient emergency = signIn("emergency@guardian.test");
        String link = "/api/v1/users/" + id + "/password-link";

        assertThat(emergency.post(link, null).code()).isEqualTo("SSO_ENABLED");

        emergency.patch("/api/v1/users/" + id, Map.of("emergency", true));
        assertThat(PasswordLinkClient.of(anonymous(), emergency.post(link, null).json())
                        .setPassword()
                        .status())
                .isEqualTo(204);
        assertThat(anonymous().login(email, PasswordLinkClient.NEW_PASSWORD).status())
                .isEqualTo(204);
    }

    @Test
    void whenPersonDidNotSignInForOneWeek_thenTheirAgentsStop() {
        long id = createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);
        ApiClient asha = signInWithSso(email);
        addToProject(MAIN, id, "EDITOR");
        String secret = asha.post("/api/v1/agent-tokens", Map.of("name", "Laptop"))
                .json()
                .path("secret")
                .asString();
        assertThat(askAsAgent(secret)).isNotEqualTo(401);
        AgentProgram program = new AgentProgram(anonymous());
        JsonNode tokens = program.connect(asha, Map.of());

        jdbc.sql("update app_user set last_login_at = now() - interval '8 days'")
                .update();

        assertThat(askAsAgent(secret)).isEqualTo(401);
        assertThat(program.refresh(tokens).status()).isEqualTo(400);
        assertThat(asha.get("/api/v1/agent-tokens").json().at("/items/0/status").asString())
                .isEqualTo("SIGN_IN_NEEDED");

        signInWithSso(email);
        assertThat(askAsAgent(secret)).isNotEqualTo(401);
    }

    @Test
    void whenPersonSignsOutAtTheProvider_thenTheirSessionsEnd() {
        Testcontainers.exposeHostPorts(port);
        IdentityProvider.sendSignOutsTo(
                "http://host.testcontainers.internal:" + port + "/api/v1/auth/sso/backchannel-logout");
        createUser(email, "MEMBER");
        createUser("other-" + email, "MEMBER");
        String person = IdentityProvider.createPerson(email, true);
        IdentityProvider.createPerson("other-" + email, true);
        ApiClient asha = signInWithSso(email);
        ApiClient other = signInWithSso("other-" + email);

        IdentityProvider.signOutEverywhere(person);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(asha.get("/api/v1/auth/me").status()).isEqualTo(401));
        assertThat(other.get("/api/v1/auth/me").status()).isEqualTo(200);
        assertThat(signInWithSso(email).get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenProviderEndsAllSessionsOfPerson_thenOnlyTheirsEnd() {
        createUser(email, "MEMBER");
        createUser("other-" + email, "MEMBER");
        String person = IdentityProvider.createPerson(email, true);
        IdentityProvider.createPerson("other-" + email, true);
        ApiClient asha = signInWithSso(email);
        ApiClient other = signInWithSso("other-" + email);

        logouts.addSubject(person, System.currentTimeMillis(), Duration.ofHours(1));

        assertThat(asha.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(other.get("/api/v1/auth/me").status()).isEqualTo(200);
        assertThat(signInWithSso(email).get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenSignOutIsNotFromTheProvider_thenItIsRefused() {
        ApiClient.Response response = anonymous()
                .send(
                        "POST",
                        START + "/backchannel-logout",
                        "logout_token=eyJhbGciOiJub25lIn0.e30.",
                        "application/x-www-form-urlencoded",
                        Map.of());

        assertThat(response.code()).isEqualTo("INVALID_REQUEST");
    }

    @Test
    void whenConsoleAsks_thenItLearnsWhatTheButtonSays() {
        assertThat(anonymous()
                        .get("/api/v1/auth/options")
                        .json()
                        .path("ssoName")
                        .asString())
                .isEqualTo("Keycloak");
        assertThat(anonymous()
                        .get("/api/v1/auth/options")
                        .json()
                        .path("rolesManaged")
                        .asBoolean())
                .isFalse();
    }

    private int askAsAgent(String secret) {
        return anonymous()
                .send(
                        "POST",
                        "/mcp",
                        "{}",
                        "application/json",
                        Map.of("Authorization", "Bearer " + secret, "Accept", "application/json, text/event-stream"))
                .status();
    }

    private ApiClient signInWithPasswordOf(long id) {
        jdbc.sql("update app_user set role = 'ADMIN', emergency = true where id = ?")
                .param(id)
                .update();
        ApiClient client = signIn(email);
        jdbc.sql("update app_user set role = 'MEMBER', emergency = false where id = ?")
                .param(id)
                .update();
        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(200);
        return client;
    }

    private ApiClient.Response addAdmin(ApiClient client) {
        return client.post(
                "/api/v1/users",
                Map.of("email", UUID.randomUUID() + "@guardian.test", "displayName", "New", "role", "ADMIN"));
    }

    private List<String> actions() {
        return jdbc.sql("select action from audit_event order by id")
                .query(String.class)
                .list();
    }

    private long count(String condition) {
        return jdbc.sql("select count(*) from app_user where " + condition)
                .query(Long.class)
                .single();
    }
}
