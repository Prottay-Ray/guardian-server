package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.properties.SecretsProperties;
import io.github.prottayray.guardian.server.repository.ServiceCredentialRepository;
import io.github.prottayray.guardian.server.service.AuditService;
import io.github.prottayray.guardian.server.service.MasterKeyRing;
import io.github.prottayray.guardian.server.service.MasterKeyService;
import io.github.prottayray.guardian.server.service.SecretEncryptionService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import io.github.prottayray.guardian.server.util.AesGcm;
import io.github.prottayray.guardian.server.util.Base64Url;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

// A server in the middle of a rotation: new secrets use k2, and k1 is still there.
@TestPropertySource(properties = {"guardian.secrets.active-key-id=k2", "guardian.secrets.keys.k2=" + MasterKeyTest.K2})
class MasterKeyTest extends IntegrationTest {

    static final String K2 = "8aLw4o4AZwTeNihIsNiIvP4Lr1Ia/Ncu4nKcvMeF8ME=";
    private static final String K1 = "C2JkagXsJ6josyBBnCV7AkU13xY8mecJQu/c10M7JYk=";
    private static final String KEYS = "/api/v1/master-keys";

    @Autowired
    private ServiceCredentialRepository credentials;

    @Autowired
    private SecretEncryptionService encryption;

    @Autowired
    private AuditService audit;

    @Autowired
    private Clock clock;

    @Autowired
    private TransactionTemplate transaction;

    private ApiClient admin;
    private ApiClient.Response issued;
    private SdkClient sdk;

    @BeforeEach
    void createCredentialWithOldKey() {
        admin = signedInAs("ADMIN");
        long serviceId = admin.post("/api/v1/services", Map.of("name", "booking"))
                .json()
                .path("id")
                .asLong();
        issued = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT);
        sdk = new SdkClient(anonymous(), issued);
        ServiceCredential credential = credential();
        setCiphertext(encryptionWith("k1", Map.of("k1", K1))
                .encrypt(credential.getServiceId(), credential.getEnvironmentId(), encryption.decrypt(credential)));
    }

    @Test
    void whenSecretsMoveToNewKey_thenServicesNoticeNothingAndOldKeyCanGo() {
        assertThat(admin.get(KEYS).json().path("items").toString())
                .isEqualTo("[{\"id\":\"k1\",\"status\":\"OLD\",\"credentials\":1,\"removable\":false},"
                        + "{\"id\":\"k2\",\"status\":\"ACTIVE\",\"credentials\":0,\"removable\":false}]");
        assertThat(sdk.pull(null).status()).isEqualTo(200);

        ApiClient.Response moved = admin.post(KEYS + "/re-encrypt", null);

        assertThat(moved.status()).isEqualTo(200);
        assertThat(moved.json().path("items").get(0).path("removable").asBoolean())
                .isTrue();
        assertThat(moved.json().path("items").get(1).path("credentials").asLong())
                .isEqualTo(1);
        assertThat(credential().getSecretCiphertext()).startsWith("v2.k2.");
        assertThat(sdk.pull(null).status()).isEqualTo(200);
        assertThatCode(() -> start("k2", Map.of("k2", K2), List.of())).doesNotThrowAnyException();
        String entries = "/api/v1/audit-events?action=SECRETS_RE_ENCRYPTED";
        assertThat(admin.get(entries)
                        .json()
                        .path("items")
                        .get(0)
                        .path("changes")
                        .toString())
                .contains("\"k1\"", "\"k2\"");
        admin.post(KEYS + "/re-encrypt", null);
        assertThat(admin.get(entries).json().path("items").size()).isEqualTo(1);
    }

    // Such a secret could still be copied to another environment.
    @Test
    void whenSecretHasTheOldFormat_thenItWorksAndMovingWritesTheNewOne() {
        ServiceCredential credential = credential();
        byte[] payload = AesGcm.encrypt(
                new SecretKeySpec(Base64.getDecoder().decode(K2), "AES"),
                encryption.decrypt(credential),
                ("guardian:service:" + credential.getServiceId()).getBytes(StandardCharsets.UTF_8));
        setCiphertext("v1.k2." + Base64Url.encode(payload));
        assertThat(sdk.pull(null).status()).isEqualTo(200);

        assertThat(admin.post(KEYS + "/re-encrypt", null).status()).isEqualTo(200);

        assertThat(credential().getSecretCiphertext()).startsWith("v2.k2.");
        assertThat(sdk.pull(null).status()).isEqualTo(200);
    }

    @Test
    void whenPasswordWasNotConfirmedLately_thenSecretsStayAsTheyAre() {
        forgetPasswordConfirmations();

        assertThat(admin.post(KEYS + "/re-encrypt", null).code()).isEqualTo("REAUTHENTICATION_REQUIRED");
        assertThat(credential().getSecretCiphertext()).startsWith("v2.k1.");
    }

    @Test
    void whenOldKeyIsRemovedTooEarly_thenServerDoesNotStart() {
        assertThatThrownBy(() -> start("k2", Map.of("k2", K2), List.of()))
                .hasMessageContaining("The master key k1 is missing, and 1 credentials are still encrypted with it")
                .hasMessageContaining("GUARDIAN_LOST_MASTER_KEYS=k1");
        assertThatThrownBy(() -> start("k1", Map.of("k1", K2), List.of()))
                .hasMessageContaining("The master key k1 is not the one that credential 1 was encrypted with");
    }

    @Test
    void whenKeyIsLost_thenServerStartsWithoutIt() {
        assertThatCode(() -> start("k2", Map.of("k2", K2), List.of("k1"))).doesNotThrowAnyException();
    }

    @Test
    void whenOnlyEndedCredentialsUseOldKey_thenItIsNotNeeded() {
        jdbc.sql("""
                        update service_credential set status = 'RETIRING',
                          created_at = now() - interval '2 hours', expires_at = now() - interval '1 hour'
                        """).update();

        assertThatCode(() -> start("k2", Map.of("k2", K2), List.of())).doesNotThrowAnyException();
        assertThat(admin.get(KEYS).json().path("items").get(0).path("removable").asBoolean())
                .isTrue();
    }

    @Test
    void whenKeyOfCredentialIsMissing_thenOnlyThisServiceIsRefused() {
        setCiphertext(credential().getSecretCiphertext().replace("v2.k1.", "v2.k0."));

        assertThat(sdk.pull(null).status()).isEqualTo(401);
        assertThat(admin.get(KEYS).json().path("items").get(0).path("status").asString())
                .isEqualTo("MISSING");
        admin.post(KEYS + "/re-encrypt", null);
        assertThat(credential().getSecretCiphertext()).startsWith("v2.k0.");
    }

    // The other change read the credential before the secrets moved, and writes it afterwards.
    @Test
    void whenCredentialChangesAtTheSameTime_thenItKeepsItsNewCiphertext() {
        transaction.executeWithoutResult(status -> {
            ServiceCredential credential =
                    credentials.findById(credential().getId()).orElseThrow();
            Thread mover = new Thread(() -> admin.post(KEYS + "/re-encrypt", null));
            mover.start();
            join(mover);
            credential.retire(Instant.now().plusSeconds(60));
        });

        assertThat(credential().getSecretCiphertext()).startsWith("v2.k2.");
        assertThat(credential().getExpiresAt()).isNotNull();
        assertThat(sdk.pull(null).status()).isEqualTo(200);
    }

    private static void join(Thread thread) {
        try {
            thread.join();
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ServiceCredential credential() {
        return credentials.findById(issued.json().path("credentialId").asLong()).orElseThrow();
    }

    private void setCiphertext(String ciphertext) {
        jdbc.sql("update service_credential set secret_ciphertext = ?")
                .param(ciphertext)
                .update();
    }

    private void start(String activeKeyId, Map<String, String> keys, List<String> lostKeys) {
        MasterKeyRing ring = new MasterKeyRing(new SecretsProperties(activeKeyId, keys, lostKeys));
        new MasterKeyService(ring, new SecretEncryptionService(ring), credentials, audit, clock).run(null);
    }

    private static SecretEncryptionService encryptionWith(String activeKeyId, Map<String, String> keys) {
        return new SecretEncryptionService(new MasterKeyRing(new SecretsProperties(activeKeyId, keys, List.of())));
    }
}
