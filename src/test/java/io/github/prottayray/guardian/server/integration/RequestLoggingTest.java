package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.PasswordLinkClient;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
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
    void whenPathHasEncodedLineBreak_thenItStaysOnItsLine(CapturedOutput output) {
        anonymous().get("/api/v1/unknown%0D%0Aforged-line");

        assertThat(output).contains("GET /api/v1/unknown%0D%0Aforged-line -> ");
        assertThat(output.getAll().lines()).noneMatch(line -> line.startsWith("forged-line"));
    }

    @Test
    void whenUsersSignInAndSetPasswords_thenPersonalDataAndSecretsAreNotLogged(CapturedOutput output) {
        ApiClient admin = signedInAs("ADMIN");
        anonymous().login("admin@guardian.test", "wrong-password-value");
        Map<String, String> invitation =
                Map.of("email", "invited@guardian.test", "displayName", "Invited Person", "role", "MEMBER");
        long userId = admin.post("/api/v1/users", invitation).json().path("id").asLong();
        PasswordLinkClient link = PasswordLinkClient.of(
                anonymous(),
                admin.post("/api/v1/users/" + userId + "/password-link", null).json());

        assertThat(link.setPassword().status()).isEqualTo(204);
        assertThat(output)
                .contains("User " + link.userId() + " set a password through a link")
                .doesNotContain(
                        PASSWORD,
                        "wrong-password-value",
                        PasswordLinkClient.NEW_PASSWORD,
                        link.token(),
                        "@guardian.test",
                        "Invited Person",
                        admin.cookie("GUARDIAN_SESSION"),
                        admin.cookie("XSRF-TOKEN"));
    }

    @Test
    void whenSdkRequestIsSigned_thenSecretAndSignatureAreNotLogged(CapturedOutput output) {
        forgetRejections();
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
                .contains("Rejected SDK request from 127.0.0.1: nonce reuse of credential ")
                .doesNotContain(credential.json().path("secret").asString(), headers.get("X-Signature"), nonce);
    }

    @Test
    void whenManyRequestsHaveWrongSignature_thenLogSaysWhoButOnlyOnce(CapturedOutput output) {
        forgetRejections();
        ApiClient admin = signedInAs("ADMIN");
        long serviceId = admin.post("/api/v1/services", Map.of("name", "booking"))
                .json()
                .path("id")
                .asLong();
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        for (int attempt = 0; attempt < 30; attempt++) {
            Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());
            headers.put("X-Signature", "wrong");
            assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(401);
        }

        assertThat(output.getAll().lines().filter(line -> line.contains("signature mismatch of credential ")))
                .singleElement()
                .satisfies(line -> assertThat(line).contains(" WARN ", "from 127.0.0.1", " of service " + serviceId));
        assertThat(output.getAll().lines())
                .noneMatch(line -> line.contains(" INFO ") && line.contains("GET /sdk/v1/flows -> 401"));
        assertThat(sdk.pull(null).status()).isEqualTo(200);
        assertThat(output).contains("GET /sdk/v1/flows -> 200");
    }

    @Test
    void whenTwoRequestsRace_thenTheLoserIsOneLineInTheLog(CapturedOutput output) {
        ApiClient admin = signedInAs("ADMIN");
        List<CompletableFuture<Integer>> calls = new ArrayList<>();
        for (int call = 0; call < 40; call++) {
            Map<String, String> user = Map.of(
                    "email", "race" + call / 4 + "@guardian.test", "displayName", "Racing Person", "role", "MEMBER");
            calls.add(CompletableFuture.supplyAsync(
                    () -> admin.post("/api/v1/users", user).status()));
        }
        List<Integer> statuses = calls.stream().map(CompletableFuture::join).toList();

        assertThat(statuses).containsOnly(201, 409);
        assertThat(output)
                .contains("Rejected write that conflicts with existing data: constraint ")
                .doesNotContain("\tat ", "@guardian.test");
    }

    @Test
    void whenTextCannotBeStored_thenRequestIsInvalid(CapturedOutput output) {
        ApiClient admin = signedInAs("ADMIN");

        assertThat(admin.get("/api/v1/flows?name=%00").code()).isEqualTo("INVALID_REQUEST");
        assertThat(admin.post("/api/v1/services", Map.of("name", "a\u0000b")).code())
                .isEqualTo("INVALID_REQUEST");
        assertThat(output).doesNotContain("\tat ");
    }
}
