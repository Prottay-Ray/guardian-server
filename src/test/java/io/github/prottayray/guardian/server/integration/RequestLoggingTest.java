package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingTest extends IntegrationTest {

    private static final String REQUEST_ID = "X-Request-ID";

    @Test
    void whenRequestHasNoId_thenGeneratedIdIsReturnedAndLogged(CapturedOutput output) {
        ApiClient.Response response = anonymous().get("/api/v1/auth/me");

        String requestId = response.headers().firstValue(REQUEST_ID).orElseThrow();
        assertThat(requestId).hasSize(36);
        assertThat(output.getAll().lines())
                .anyMatch(line -> line.contains("[" + requestId + "]") && line.contains("GET /api/v1/auth/me -> 401"));
    }

    @Test
    void whenCallerSendsRequestId_thenItIsKept(CapturedOutput output) {
        ApiClient.Response response = anonymous().get("/api/v1/auth/me", Map.of(REQUEST_ID, "trace-42"));

        assertThat(response.headers().firstValue(REQUEST_ID)).hasValue("trace-42");
        assertThat(output).contains("[trace-42]");
    }

    @Test
    void whenCallerSendsMalformedRequestId_thenItIsReplaced(CapturedOutput output) {
        ApiClient.Response response = anonymous().get("/api/v1/auth/me", Map.of(REQUEST_ID, "fake id] INFO"));

        assertThat(response.headers().firstValue(REQUEST_ID).orElseThrow()).hasSize(36);
        assertThat(output).doesNotContain("fake id");
    }

    @Test
    void whenRequestHasQueryString_thenItIsNotLogged(CapturedOutput output) {
        signedInAs("ADMIN").get("/api/v1/users?limit=1&cursor=private-value");

        assertThat(output).contains("GET /api/v1/users -> ").doesNotContain("private-value");
    }

    @Test
    void whenUsersSignInAndSetPasswords_thenPersonalDataAndSecretsAreNotLogged(CapturedOutput output) {
        ApiClient admin = signedInAs("ADMIN");
        anonymous().login("admin@guardian.test", "wrong-password-value");
        Map<String, String> invitation =
                Map.of("email", "invited@guardian.test", "displayName", "Invited Person", "role", "MEMBER");
        long userId = admin.post("/api/v1/users", invitation).json().path("id").asLong();
        String url = admin.post("/api/v1/users/" + userId + "/password-link", null)
                .json()
                .path("url")
                .asString();
        String token = url.substring(url.indexOf("token=") + "token=".length());
        Map<String, Object> newPassword = Map.of("userId", userId, "token", token, "password", "brand-new-password");

        assertThat(anonymous().post("/api/v1/auth/set-password", newPassword).status())
                .isEqualTo(204);
        assertThat(output)
                .contains("User " + userId + " set a password through a link")
                .doesNotContain(
                        PASSWORD,
                        "wrong-password-value",
                        "brand-new-password",
                        token,
                        "@guardian.test",
                        "Invited Person",
                        admin.cookie("GUARDIAN_SESSION"),
                        admin.cookie("XSRF-TOKEN"));
    }

    @Test
    void whenSdkRequestIsSigned_thenSecretAndSignatureAreNotLogged(CapturedOutput output) {
        ApiClient admin = signedInAs("ADMIN");
        long serviceId = admin.post("/api/v1/services", Map.of("name", "booking"))
                .json()
                .path("id")
                .asLong();
        ApiClient.Response credential = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT);
        SdkClient sdk = new SdkClient(anonymous(), credential);
        String nonce = SdkClient.newNonce();
        Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), nonce);

        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(200);
        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(401);
        assertThat(output)
                .contains("Rejected SDK request: nonce reuse")
                .doesNotContain(credential.json().path("secret").asString(), headers.get("X-Signature"), nonce);
    }
}
