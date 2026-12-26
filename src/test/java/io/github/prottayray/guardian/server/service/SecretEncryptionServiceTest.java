package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.properties.SecretsProperties;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SecretEncryptionServiceTest {

    private static final String KEY_1 = key((byte) 1);
    private static final String KEY_2 = key((byte) 2);
    private static final byte[] SECRET = {1, 2, 3, 4};
    // Written by the version before v2, for service 7 with KEY_1.
    private static final String WITHOUT_ENVIRONMENT = "v1.k1._7HPQ48UIv2AJcqkkPYQAI0X9xlSUrFMYzDXfMrsto4";

    @Test
    void whenSecretIsEncrypted_thenItCanBeDecrypted() {
        SecretEncryptionService encryption = encryptionWith("k1", Map.of("k1", KEY_1));
        String ciphertext = encryption.encrypt(7, 1, SECRET);

        assertThat(encryption.decrypt(credential(7, 1, ciphertext))).isEqualTo(SECRET);
        assertThat(encryption.encrypt(7, 1, SECRET)).isNotEqualTo(ciphertext);
    }

    @Test
    void whenMasterKeyIsRotated_thenOlderSecretsStayReadable() {
        String ciphertext = encryptionWith("k1", Map.of("k1", KEY_1)).encrypt(7, 1, SECRET);

        SecretEncryptionService rotated = encryptionWith("k2", Map.of("k1", KEY_1, "k2", KEY_2));

        assertThat(rotated.decrypt(credential(7, 1, ciphertext))).isEqualTo(SECRET);
        assertThat(rotated.encrypt(7, 1, SECRET)).startsWith("v2.k2.");
    }

    @Test
    void whenCiphertextIsMoved_thenDecryptionFails() {
        SecretEncryptionService encryption = encryptionWith("k1", Map.of("k1", KEY_1));
        String ciphertext = encryption.encrypt(7, 1, SECRET);

        assertThatThrownBy(() -> encryption.decrypt(credential(8, 1, ciphertext)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encryption.decrypt(credential(7, 3, ciphertext)))
                .isInstanceOf(IllegalStateException.class);
        // The format cannot be changed to the one that says nothing about the environment.
        assertThatThrownBy(() -> encryption.decrypt(credential(7, 3, ciphertext.replaceFirst("v2", "v1"))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void whenSecretIsFromBeforeEnvironmentsWereBound_thenItStaysReadable() {
        SecretEncryptionService encryption = encryptionWith("k1", Map.of("k1", KEY_1));

        assertThat(encryption.decrypt(credential(7, 1, WITHOUT_ENVIRONMENT))).isEqualTo(SECRET);
    }

    @Test
    void whenMasterKeyIsMissingOrTooShort_thenStartupFails() {
        assertThatThrownBy(() -> encryptionWith("k2", Map.of("k1", KEY_1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encryptionWith("k1", Map.of("k1", "")))
                .hasMessageContaining("Set GUARDIAN_MASTER_KEY");
        assertThatThrownBy(() -> encryptionWith("k1", Map.of("k1", "c2hvcnQ=")))
                .isInstanceOf(IllegalStateException.class);
    }

    private static SecretEncryptionService encryptionWith(String activeKeyId, Map<String, String> keys) {
        return new SecretEncryptionService(new MasterKeyRing(new SecretsProperties(activeKeyId, keys, List.of())));
    }

    private static ServiceCredential credential(long serviceId, long environmentId, String ciphertext) {
        return ServiceCredential.issue(serviceId, environmentId, ciphertext, Instant.EPOCH);
    }

    private static String key(byte value) {
        byte[] key = new byte[32];
        Arrays.fill(key, value);
        return Base64.getEncoder().encodeToString(key);
    }
}
