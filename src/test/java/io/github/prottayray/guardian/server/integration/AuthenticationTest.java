package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.service.BootstrapAdminService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.redis.connection.DataType;
import tools.jackson.databind.JsonNode;

class AuthenticationTest extends IntegrationTest {

    private static final Map<String, String> NEW_USER =
            Map.of("email", "new@guardian.test", "displayName", "New", "role", "MEMBER");

    @Autowired
    private BootstrapAdminService bootstrap;

    @Test
    void whenSingleSignOnIsOff_thenNobodyIsSentToProvider() {
        ApiClient client = anonymous();

        assertThat(client.get("/api/v1/auth/options").json().path("ssoName").isNull())
                .isTrue();
        assertThat(client.get("/api/v1/auth/sso").status()).isEqualTo(401);
        assertThat(client.send(
                                "POST",
                                "/api/v1/auth/sso/backchannel-logout",
                                "logout_token=x",
                                "application/x-www-form-urlencoded",
                                Map.of())
                        .code())
                .isEqualTo("NOT_FOUND");
    }

    @Test
    void whenCredentialsAreValid_thenSessionIsCreated() {
        createUser("admin@guardian.test", "ADMIN");
        ApiClient client = anonymous();

        assertThat(client.login("ADMIN@guardian.test", PASSWORD).status()).isEqualTo(204);

        ApiClient.Response me = client.get("/api/v1/auth/me");
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.json().path("role").asString()).isEqualTo("ADMIN");
        assertThat(me.json().path("lastLoginAt").isNull()).isFalse();
        assertThat(me.json().has("passwordHash")).isFalse();
    }

    @Test
    void whenPasswordIsSetOrChanged_thenOnlyItsArgon2idHashIsStored() {
        PasswordLinkClient link = invite(signedInAs("ADMIN"));

        assertThat(link.setPassword().status()).isEqualTo(204);
        assertThat(storedPassword(link.userId()))
                .startsWith("$argon2id$")
                .doesNotContain(PasswordLinkClient.NEW_PASSWORD);

        ApiClient person = anonymous();
        person.login("new@guardian.test", PasswordLinkClient.NEW_PASSWORD);
        assertThat(person.post(
                                "/api/v1/auth/change-password",
                                Map.of("currentPassword", PasswordLinkClient.NEW_PASSWORD, "newPassword", PASSWORD))
                        .status())
                .isEqualTo(204);
        assertThat(storedPassword(link.userId())).startsWith("$argon2id$").doesNotContain(PASSWORD);
    }

    private String storedPassword(long userId) {
        return jdbc.sql("select password_hash from app_user where id = ?")
                .param(userId)
                .query(String.class)
                .single();
    }

    @Test
    void whenPasswordIsWrong_thenProblemIsReturnedInsteadOfRedirect() {
        createUser("admin@guardian.test", "ADMIN");

        ApiClient.Response response = anonymous().login("admin@guardian.test", "wrong");

        assertThat(response.status()).isEqualTo(401);
        assertThat(response.code()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void whenRequestIsAnonymous_thenUnauthenticatedIsReturned() {
        assertThat(anonymous().get("/api/v1/auth/me").code()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void whenCsrfTokenIsMissing_thenWriteIsRejected() {
        ApiClient client = signedInAs("ADMIN");

        ApiClient.Response response =
                client.send("POST", "/api/v1/auth/logout", null, null, Map.of("X-XSRF-TOKEN", "invalid"));

        assertThat(response.status()).isEqualTo(403);
        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenUserLogsIn_thenSessionIdChanges() {
        createUser("admin@guardian.test", "ADMIN");
        ApiClient client = signIn("admin@guardian.test");
        String first = client.cookie("GUARDIAN_SESSION");

        client.login("admin@guardian.test", PASSWORD);

        assertThat(client.cookie("GUARDIAN_SESSION")).isNotEqualTo(first);
    }

    @Test
    void whenUserLogsOut_thenSessionEnds() {
        ApiClient client = signedInAs("ADMIN");

        assertThat(client.post("/api/v1/auth/logout", null).status()).isEqualTo(204);
        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void whenNoProxyIsTrusted_thenForwardedAddressIsIgnored() {
        anonymous()
                .send(
                        "POST",
                        "/api/v1/auth/login",
                        "email=x@guardian.test&password=wrong",
                        "application/x-www-form-urlencoded",
                        Map.of("X-Forwarded-For", "203.0.113.9"));

        assertThat(redis.keys("*:login:IP:*")).singleElement().asString().endsWith(":127.0.0.1");
    }

    @Test
    void whenLoginAttemptsExceedLimit_thenAccountIsThrottled() {
        createUser("admin@guardian.test", "ADMIN");
        ApiClient client = anonymous();
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(client.login("admin@guardian.test", "wrong").status()).isEqualTo(401);
        }

        assertThat(client.login("admin@guardian.test", PASSWORD).code()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void whenAuthenticationVersionChanges_thenExistingSessionIsRejected() {
        ApiClient client = signedInAs("ADMIN");

        jdbc.sql("update app_user set authentication_version = authentication_version + 1")
                .update();

        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    // Another release can store it in a form that this one does not know.
    @Test
    void whenSessionCannotBeRead_thenPersonHasToSignInAgain() {
        ApiClient viewer = signedInAs("VIEWER");
        redis.keys("spring:session:sessions:*").stream()
                .filter(key -> redis.type(key) == DataType.HASH)
                .forEach(key -> redis.opsForHash().put(key, "sessionAttr:SPRING_SECURITY_CONTEXT", "unknown"));

        assertThat(viewer.get("/api/v1/auth/me").code()).isEqualTo("UNAUTHENTICATED");
        assertThat(viewer.login("viewer@guardian.test", PASSWORD).status()).isEqualTo(204);
        assertThat(viewer.get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @Test
    void whenPasswordChanges_thenEverySessionEnds() {
        ApiClient client = signedInAs("ADMIN");
        ApiClient other = signIn("admin@guardian.test");

        assertThat(client.post(
                                "/api/v1/auth/change-password",
                                Map.of("currentPassword", PASSWORD, "newPassword", PasswordLinkClient.NEW_PASSWORD))
                        .status())
                .isEqualTo(204);

        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(other.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(anonymous()
                        .login("admin@guardian.test", PasswordLinkClient.NEW_PASSWORD)
                        .status())
                .isEqualTo(204);
    }

    @Test
    void whenInvitedUserSetsPassword_thenAccountIsActivated() {
        PasswordLinkClient link = invite(signedInAs("ADMIN"));

        assertThat(link.isUsable()).isTrue();
        assertThat(link.setPassword().status()).isEqualTo(204);

        assertThat(anonymous()
                        .login("new@guardian.test", PasswordLinkClient.NEW_PASSWORD)
                        .status())
                .isEqualTo(204);
    }

    @Test
    void whenEmailIsDisabled_thenLinkIsCreatedSeparatelyAndNeedsNoCode() {
        ApiClient admin = signedInAs("ADMIN");

        ApiClient.Response created = admin.post("/api/v1/users", NEW_USER);
        long userId = created.json().path("id").asLong();
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.json().path("status").asString()).isEqualTo("INVITED");
        assertThat(created.json().path("passwordLink").isNull()).isTrue();

        JsonNode link =
                admin.post("/api/v1/users/" + userId + "/password-link", null).json();
        assertThat(link.path("delivery").asString()).isEqualTo("EMAIL_DISABLED");
        assertThat(link.path("url").asString()).startsWith("https://console.test/set-password#user=" + userId);
        PasswordLinkClient recipient = PasswordLinkClient.of(anonymous(), link);
        assertThat(recipient.check().path("codeRequired").asBoolean()).isFalse();
        assertThat(recipient.setPassword().status()).isEqualTo(204);
    }

    @Test
    void whenEmailIsDisabled_thenForgottenPasswordNeedsAnAdministrator() {
        ApiClient client = anonymous();

        assertThat(client.get("/api/v1/auth/options")
                        .json()
                        .path("emailEnabled")
                        .asBoolean())
                .isFalse();
        assertThat(client.post("/api/v1/auth/forgot-password", Map.of("email", "new@guardian.test"))
                        .code())
                .isEqualTo("EMAIL_DISABLED");
    }

    @Test
    void whenPasswordTokenIsReplayed_thenItIsRejected() {
        PasswordLinkClient link = invite(signedInAs("ADMIN"));
        link.setPassword();

        assertThat(link.setPassword().code()).isEqualTo("INVALID_PASSWORD_TOKEN");
    }

    @Test
    void whenPasswordLinkIsReissued_thenOlderTokenIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        PasswordLinkClient older = invite(admin);
        PasswordLinkClient newer = PasswordLinkClient.of(
                anonymous(),
                admin.post("/api/v1/users/" + older.userId() + "/password-link", null)
                        .json());

        assertThat(older.setPassword().status()).isEqualTo(400);
        assertThat(newer.setPassword().status()).isEqualTo(204);
    }

    @Test
    void whenPasswordTokenExpires_thenItIsRejected() {
        PasswordLinkClient link = invite(signedInAs("ADMIN"));
        String key = "AUTH:PASSWORD_LINKS:" + link.userId();
        assertThat(redis.getExpire(key)).isPositive();

        redis.expire(key, Duration.ZERO);

        assertThat(link.setPassword().status()).isEqualTo(400);
    }

    @Test
    void whenAccountChangesAfterLinkIsIssued_thenTokenIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        PasswordLinkClient link = invite(admin);
        admin.patch("/api/v1/users/" + link.userId(), Map.of("role", "ADMIN"));

        assertThat(link.isUsable()).isFalse();
        assertThat(link.setPassword().status()).isEqualTo(400);
    }

    @Test
    void whenEmailIsChanged_thenRequestIsRefused() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = createUser("member@guardian.test", "MEMBER");

        ApiClient.Response refused = admin.patch(
                "/api/v1/users/" + userId, Map.of("email", "other@guardian.test", "displayName", "Renamed"));

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.json().path("errors").path(0).path("field").asString())
                .isEqualTo("email");
        assertThat(admin.get("/api/v1/users/" + userId)
                        .json()
                        .path("displayName")
                        .asString())
                .isNotEqualTo("Renamed");
    }

    @Test
    void whenAuthenticationIsNotRecent_thenPasswordLinkRequiresReauthentication() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin).userId();
        forgetPasswordConfirmations();

        assertThat(admin.post("/api/v1/users/" + userId + "/password-link", null)
                        .code())
                .isEqualTo("REAUTHENTICATION_REQUIRED");

        assertThat(admin.post("/api/v1/auth/reauthenticate", Map.of("password", "wrong"))
                        .status())
                .isEqualTo(401);
        assertThat(admin.post("/api/v1/auth/reauthenticate", Map.of("password", PASSWORD))
                        .status())
                .isEqualTo(204);
        assertThat(admin.post("/api/v1/users/" + userId + "/password-link", null)
                        .status())
                .isEqualTo(200);
    }

    @Test
    void whenAuthenticationIsNotRecent_thenChangingAccessRequiresReauthentication() {
        ApiClient admin = signedInAs("ADMIN");
        String user = "/api/v1/users/" + createUser("member@guardian.test", "MEMBER");
        forgetPasswordConfirmations();

        for (Map<String, String> change : List.of(Map.of("role", "ADMIN"), Map.of("status", "INACTIVE"))) {
            assertThat(admin.patch(user, change).code()).isEqualTo("REAUTHENTICATION_REQUIRED");
        }
        assertThat(admin.post("/api/v1/users", Map.of("email", "a@guardian.test", "displayName", "A", "role", "ADMIN"))
                        .code())
                .isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(admin.patch(user, Map.of("displayName", "New", "role", "MEMBER", "status", "ACTIVE"))
                        .status())
                .isEqualTo(200);
        assertThat(admin.post("/api/v1/users", NEW_USER).status()).isEqualTo(201);

        admin.post("/api/v1/auth/reauthenticate", Map.of("password", PASSWORD));
        assertThat(admin.patch(user, Map.of("role", "ADMIN")).status()).isEqualTo(200);
    }

    @Test
    void whenLastAdminIsDemotedOrDeactivated_thenChangeIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        long id = admin.get("/api/v1/auth/me").json().path("id").asLong();

        assertThat(admin.patch("/api/v1/users/" + id, Map.of("role", "MEMBER")).code())
                .isEqualTo("LAST_ADMIN");
        assertThat(admin.patch("/api/v1/users/" + id, Map.of("status", "INACTIVE"))
                        .code())
                .isEqualTo("LAST_ADMIN");
    }

    @Test
    void whenTwoAdminsAreDemotedConcurrently_thenOneRemains() {
        long first = createUser("first@guardian.test", "ADMIN");
        long second = createUser("second@guardian.test", "ADMIN");
        ApiClient firstClient = signIn("first@guardian.test");
        ApiClient secondClient = signIn("second@guardian.test");

        List<CompletableFuture<ApiClient.Response>> demotions = List.of(
                CompletableFuture.supplyAsync(
                        () -> firstClient.patch("/api/v1/users/" + second, Map.of("role", "MEMBER"))),
                CompletableFuture.supplyAsync(
                        () -> secondClient.patch("/api/v1/users/" + first, Map.of("role", "MEMBER"))));
        demotions.forEach(CompletableFuture::join);

        assertThat(jdbc.sql("select count(*) from app_user where role = 'ADMIN'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void whenUserIsDeactivated_thenSessionEndsAndLoginFails() {
        ApiClient admin = signedInAs("ADMIN");
        long viewerId = createUser("viewer@guardian.test", "MEMBER");
        ApiClient viewer = signIn("viewer@guardian.test");

        admin.patch("/api/v1/users/" + viewerId, Map.of("status", "INACTIVE"));

        assertThat(viewer.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(anonymous().login("viewer@guardian.test", PASSWORD).status()).isEqualTo(401);
        assertThat(admin.post("/api/v1/users/" + viewerId + "/password-link", null)
                        .status())
                .isEqualTo(409);
    }

    @Test
    void whenUsersExist_thenBootstrapCreatesNoAdmin() {
        createUser("viewer@guardian.test", "MEMBER");

        bootstrap.run(new DefaultApplicationArguments());

        assertThat(jdbc.sql("select count(*) from app_user").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void whenUserListExceedsLimit_thenCursorReturnsRemainingUsers() {
        ApiClient admin = signedInAs("ADMIN");
        createUser("b@guardian.test", "MEMBER");
        createUser("c@guardian.test", "MEMBER");

        ApiClient.Response first = admin.get("/api/v1/users?limit=2");
        ApiClient.Response second = admin.get("/api/v1/users?limit=2&cursor="
                + first.json().path("nextCursor").asString());

        assertThat(first.json().path("items").size()).isEqualTo(2);
        assertThat(second.json().path("items").size()).isEqualTo(1);
        assertThat(second.json().path("nextCursor").isNull()).isTrue();
        assertThat(admin.get("/api/v1/users?cursor=%21").code()).isEqualTo("INVALID_CURSOR");
        assertThat(admin.get("/api/v1/users?limit=0").status()).isEqualTo(400);
    }

    @Test
    void whenRequestBodyIsInvalid_thenFieldErrorsAreReturned() {
        ApiClient.Response response = signedInAs("ADMIN")
                .post("/api/v1/users", Map.of("email", "nope", "displayName", "x", "role", "MEMBER"));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.json().path("errors").get(0).path("field").asString())
                .isEqualTo("email");
    }

    private PasswordLinkClient invite(ApiClient admin) {
        long userId = admin.post("/api/v1/users", NEW_USER).json().path("id").asLong();
        return PasswordLinkClient.of(
                anonymous(),
                admin.post("/api/v1/users/" + userId + "/password-link", null).json());
    }
}
