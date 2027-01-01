package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CredentialTest extends IntegrationTest {

    private ApiClient admin;
    private long serviceId;
    private String credentials;

    @BeforeEach
    void createService() {
        admin = signedInAs("ADMIN");
        serviceId = admin.post("/api/v1/services", Map.of("name", "booking"))
                .json()
                .path("id")
                .asLong();
        credentials = "/api/v1/services/" + serviceId + "/credentials";
    }

    @Test
    void whenCredentialIsGenerated_thenSecretIsReturnedOnceAndStoredEncrypted() {
        ApiClient.Response issued = admin.post(credentials, IN_DEVELOPMENT);
        String secret = issued.json().path("secret").asString();

        assertThat(issued.status()).isEqualTo(201);
        assertThat(secret).hasSize(43);
        assertThat(jdbc.sql("select secret_ciphertext from service_credential")
                        .query(String.class)
                        .single())
                .startsWith("v2.k1.")
                .doesNotContain(secret);
        assertThat(admin.get(credentials).json().toString())
                .doesNotContain(secret)
                .doesNotContain("iphertext");
        assertThat(admin.post(credentials, IN_DEVELOPMENT).status()).isEqualTo(409);
    }

    // Every request is signed with the name, so another one would lock the service out.
    @Test
    void whenUpdateSendsAnotherName_thenItIsRefusedAndServiceKeepsItsName() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));

        ApiClient.Response refused =
                admin.patch("/api/v1/services/" + serviceId, Map.of("name", "renamed", "description", "New"));

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.json().path("errors").path(0).path("field").asString())
                .isEqualTo("name");
        JsonNode service = admin.get("/api/v1/services/" + serviceId).json();
        assertThat(service.path("name").asString()).isEqualTo("booking");
        assertThat(service.path("description").asString()).isNotEqualTo("New");
        assertThat(sdk.pull(null).status()).isEqualTo(200);
    }

    @Test
    void whenServiceHasSeveralEnvironments_thenEachHasItsOwnCredential() {
        Map<String, Long> inStaging = Map.of("environmentId", STAGING);
        SdkClient development = sdk(admin.post(credentials, IN_DEVELOPMENT));
        SdkClient staging = sdk(admin.post(credentials, inStaging));

        admin.patch("/api/v1/services/" + serviceId, Map.of("credentialRotationGracePeriodMs", 0));
        admin.post(credentials + "/rotate", inStaging);

        assertThat(development.pull(null).status()).isEqualTo(200);
        assertThat(staging.pull(null).status()).isEqualTo(401);
        assertThat(admin.get(credentials).json().path("items").size()).isEqualTo(3);
        assertThat(admin.get(credentials + "?environmentId=" + DEVELOPMENT)
                        .json()
                        .path("items")
                        .size())
                .isEqualTo(1);
    }

    @Test
    void whenEnvironmentIsMissingUnknownOrInactive_thenNoCredentialIsIssued() {
        admin.patch("/api/v1/environments/" + STAGING, Map.of("status", "INACTIVE"));

        assertThat(admin.post(credentials, Map.of()).status()).isEqualTo(400);
        assertThat(admin.post(credentials, Map.of("environmentId", 999)).status())
                .isEqualTo(404);
        assertThat(admin.post(credentials, Map.of("environmentId", STAGING)).status())
                .isEqualTo(409);
    }

    @Test
    void whenEnvironmentIsSwitchedOff_thenSdkIsRejected() {
        SdkClient sdk = sdk(admin.post(credentials, Map.of("environmentId", STAGING)));
        String environment = "/api/v1/environments/" + STAGING;

        admin.patch(environment, Map.of("status", "INACTIVE"));
        assertThat(sdk.pull(null).status()).isEqualTo(401);

        admin.patch(environment, Map.of("status", "ACTIVE"));
        assertThat(sdk.pull(null).status()).isEqualTo(200);
    }

    @Test
    void whenRequestIsSigned_thenSdkIsAuthenticated() {
        assertThat(sdk(admin.post(credentials, IN_DEVELOPMENT)).pull("limit=5").status())
                .isEqualTo(200);
    }

    @Test
    void whenCredentialIsRotated_thenBothWorkDuringGracePeriod() {
        SdkClient older = sdk(admin.post(credentials, IN_DEVELOPMENT));
        SdkClient newer = sdk(admin.post(credentials + "/rotate", IN_DEVELOPMENT));

        assertThat(older.pull(null).status()).isEqualTo(200);
        assertThat(newer.pull(null).status()).isEqualTo(200);

        jdbc.sql("update service_credential set expires_at = created_at where status = 'RETIRING'")
                .update();
        assertThat(older.pull(null).code()).isEqualTo("SDK_AUTHENTICATION_FAILED");
        assertThat(newer.pull(null).status()).isEqualTo(200);
    }

    @Test
    void whenGracePeriodIsZero_thenRotationRevokesOlderCredential() {
        admin.patch("/api/v1/services/" + serviceId, Map.of("credentialRotationGracePeriodMs", 0));
        SdkClient older = sdk(admin.post(credentials, IN_DEVELOPMENT));
        SdkClient newer = sdk(admin.post(credentials + "/rotate", IN_DEVELOPMENT));

        assertThat(older.pull(null).status()).isEqualTo(401);
        assertThat(newer.pull(null).status()).isEqualTo(200);
    }

    @Test
    void whenCredentialIsRevoked_thenItStopsWorkingImmediately() {
        ApiClient.Response issued = admin.post(credentials, IN_DEVELOPMENT);
        SdkClient sdk = sdk(issued);

        ApiClient.Response revoked = admin.post(
                credentials + "/" + issued.json().path("credentialId").asLong() + "/revoke", null);

        assertThat(revoked.json().path("status").asString()).isEqualTo("REVOKED");
        assertThat(revoked.json().path("revokedBy").asLong()).isPositive();
        assertThat(sdk.pull(null).status()).isEqualTo(401);
    }

    @Test
    void whenServiceIsDeactivated_thenSdkIsRejected() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));

        admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE"));

        assertThat(sdk.pull(null).status()).isEqualTo(401);
    }

    @Test
    void whenNonceIsReplayed_thenRequestIsRejected() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));
        Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());

        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(200);
        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(401);
    }

    @Test
    void whenTimestampIsOutsideWindow_thenRequestIsRejected() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));
        long now = System.currentTimeMillis();

        for (long timestamp : new long[] {now - 301_000, now + 330_000}) {
            Map<String, String> headers = sdk.sign("GET", null, "", timestamp, SdkClient.newNonce());
            assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(401);
        }
    }

    @Test
    void whenSignedPartsAreTampered_thenRequestIsRejected() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));
        long now = System.currentTimeMillis();

        Map<String, String> query = sdk.sign("GET", "limit=5", "", now, SdkClient.newNonce());
        assertThat(sdk.send("GET", "limit=6", null, query).status()).isEqualTo(401);

        Map<String, String> body = sdk.sign("POST", null, "{\"a\":1}", now, SdkClient.newNonce());
        assertThat(sdk.send("POST", null, "{\"a\":2}", body).status()).isEqualTo(401);

        Map<String, String> instance = sdk.sign("GET", null, "", now, SdkClient.newNonce());
        instance.put("X-Instance-Identifier", "instance-2");
        assertThat(sdk.send("GET", null, null, instance).status()).isEqualTo(401);
    }

    @Test
    void whenCredentialBelongsToAnotherService_thenRequestIsRejected() {
        admin.post("/api/v1/services", Map.of("name", "payment"));
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));

        Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());
        headers.put("X-Service-Name", "payment");

        assertThat(sdk.send("GET", null, null, headers).code()).isEqualTo("SDK_AUTHENTICATION_FAILED");
    }

    @Test
    void whenBodyIsTooLarge_thenItIsRefusedBeforeTheSignatureIsChecked() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));

        ApiClient.Response response = sdk.report("x".repeat(Limits.SDK_BODY_BYTES + 1));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.text()).contains("too large");
    }

    @Test
    void whenServiceIsInactiveOrUnknown_thenNoCredentialIsIssued() {
        admin.patch("/api/v1/services/" + serviceId, Map.of("status", "INACTIVE"));

        assertThat(admin.post(credentials, IN_DEVELOPMENT).status()).isEqualTo(409);
        assertThat(admin.get("/api/v1/services/999/credentials").status()).isEqualTo(404);
    }

    @Test
    void whenSignatureHeadersAreMissing_thenRequestIsRejected() {
        SdkClient sdk = sdk(admin.post(credentials, IN_DEVELOPMENT));

        assertThat(sdk.send("GET", null, null, new HashMap<>()).code()).isEqualTo("SDK_AUTHENTICATION_FAILED");
    }

    @Test
    void whenRequestUsesConsoleSession_thenSdkApiRejectsIt() {
        assertThat(admin.get("/sdk/v1/flow-versions").status()).isEqualTo(401);
    }

    private SdkClient sdk(ApiClient.Response issued) {
        return new SdkClient(anonymous(), issued);
    }
}
