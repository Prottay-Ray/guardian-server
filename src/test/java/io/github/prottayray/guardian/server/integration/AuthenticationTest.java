package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.service.BootstrapAdminService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;

class AuthenticationTest extends IntegrationTest {

    private static final String NEW_PASSWORD = "another-long-password";

    @Autowired
    private BootstrapAdminService bootstrap;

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

    @Test
    void whenPasswordChanges_thenEverySessionEnds() {
        ApiClient client = signedInAs("ADMIN");
        ApiClient other = signIn("admin@guardian.test");

        assertThat(client.post(
                                "/api/v1/auth/change-password",
                                Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))
                        .status())
                .isEqualTo(204);

        assertThat(client.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(other.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(anonymous().login("admin@guardian.test", NEW_PASSWORD).status())
                .isEqualTo(204);
    }

    @Test
    void whenInvitedUserSetsPassword_thenAccountIsActivated() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin);
        String token = issueToken(admin, userId);

        assertThat(check(userId, token)).isTrue();
        assertThat(setPassword(userId, token).status()).isEqualTo(204);

        assertThat(anonymous().login("new@guardian.test", NEW_PASSWORD).status())
                .isEqualTo(204);
    }

    @Test
    void whenPasswordTokenIsReplayed_thenItIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin);
        String token = issueToken(admin, userId);
        setPassword(userId, token);

        assertThat(setPassword(userId, token).code()).isEqualTo("INVALID_PASSWORD_TOKEN");
    }

    @Test
    void whenPasswordLinkIsReissued_thenOlderTokenIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin);
        String older = issueToken(admin, userId);
        String newer = issueToken(admin, userId);

        assertThat(setPassword(userId, older).status()).isEqualTo(400);
        assertThat(setPassword(userId, newer).status()).isEqualTo(204);
    }

    @Test
    void whenPasswordTokenExpires_thenItIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin);
        String token = issueToken(admin, userId);
        assertThat(redis.getExpire("AUTH:PASSWORD_ACTION:" + userId)).isPositive();

        redis.expire("AUTH:PASSWORD_ACTION:" + userId, Duration.ZERO);

        assertThat(setPassword(userId, token).status()).isEqualTo(400);
    }

    @Test
    void whenAccountChangesAfterLinkIsIssued_thenTokenIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin);
        String token = issueToken(admin, userId);
        admin.patch("/api/v1/users/" + userId, Map.of("role", "EDITOR"));

        assertThat(setPassword(userId, token).status()).isEqualTo(400);
    }

    @Test
    void whenAuthenticationIsNotRecent_thenPasswordLinkRequiresReauthentication() {
        ApiClient admin = signedInAs("ADMIN");
        long userId = invite(admin);
        String sessionKey = redis.keys("spring:session:sessions:*").stream()
                .filter(key ->
                        redis.opsForHash().getOperations().type(key).code().equals("hash"))
                .findFirst()
                .orElseThrow();
        redis.opsForHash().delete(sessionKey, "sessionAttr:guardian.authenticatedAt");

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
    void whenLastAdminIsDemotedOrDeactivated_thenChangeIsRejected() {
        ApiClient admin = signedInAs("ADMIN");
        long id = admin.get("/api/v1/auth/me").json().path("id").asLong();

        assertThat(admin.patch("/api/v1/users/" + id, Map.of("role", "VIEWER")).code())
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
                        () -> firstClient.patch("/api/v1/users/" + second, Map.of("role", "VIEWER"))),
                CompletableFuture.supplyAsync(
                        () -> secondClient.patch("/api/v1/users/" + first, Map.of("role", "VIEWER"))));
        demotions.forEach(CompletableFuture::join);

        assertThat(jdbc.sql("select count(*) from app_user where role = 'ADMIN'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void whenUserIsDeactivated_thenSessionEndsAndLoginFails() {
        ApiClient admin = signedInAs("ADMIN");
        long viewerId = createUser("viewer@guardian.test", "VIEWER");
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
        createUser("viewer@guardian.test", "VIEWER");

        bootstrap.run(new DefaultApplicationArguments());

        assertThat(jdbc.sql("select count(*) from app_user").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void whenUserListExceedsLimit_thenCursorReturnsRemainingUsers() {
        ApiClient admin = signedInAs("ADMIN");
        createUser("b@guardian.test", "VIEWER");
        createUser("c@guardian.test", "VIEWER");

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
                .post("/api/v1/users", Map.of("email", "nope", "displayName", "x", "role", "VIEWER"));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.json().path("errors").get(0).path("field").asString())
                .isEqualTo("email");
    }

    private long invite(ApiClient admin) {
        return admin.post("/api/v1/users", Map.of("email", "new@guardian.test", "displayName", "New", "role", "VIEWER"))
                .json()
                .path("id")
                .asLong();
    }

    private String issueToken(ApiClient admin, long userId) {
        String url = admin.post("/api/v1/users/" + userId + "/password-link", null)
                .json()
                .path("url")
                .asString();
        assertThat(url).startsWith("https://console.test/set-password#user=" + userId);
        return url.substring(url.indexOf("token=") + 6);
    }

    private boolean check(long userId, String token) {
        return anonymous()
                .post("/api/v1/auth/set-password/check", Map.of("userId", userId, "token", token))
                .json()
                .path("usable")
                .asBoolean();
    }

    private ApiClient.Response setPassword(long userId, String token) {
        return anonymous()
                .post("/api/v1/auth/set-password", Map.of("userId", userId, "token", token, "password", NEW_PASSWORD));
    }
}
