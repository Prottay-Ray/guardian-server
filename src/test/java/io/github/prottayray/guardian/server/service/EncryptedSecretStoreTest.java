package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.model.StoredSecret;
import io.github.prottayray.guardian.server.properties.SecretsProperties;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EncryptedSecretStoreTest {

    private static final String KEY_1 = key((byte) 1);
    private static final String KEY_2 = key((byte) 2);
    private static final byte[] SECRET = {1, 2, 3, 4};

    @Test
    void whenSecretIsStored_thenItCanBeRetrieved() {
        EncryptedSecretStore store = store("k1", Map.of("k1", KEY_1));
        String ciphertext = store.store(7, SECRET).ciphertext();

        assertThat(store.retrieve(credential(7, ciphertext))).isEqualTo(SECRET);
        assertThat(store.store(7, SECRET).ciphertext()).isNotEqualTo(ciphertext);
    }

    @Test
    void whenMasterKeyIsRotated_thenOlderSecretsStayReadable() {
        String ciphertext = store("k1", Map.of("k1", KEY_1)).store(7, SECRET).ciphertext();

        EncryptedSecretStore rotated = store("k2", Map.of("k1", KEY_1, "k2", KEY_2));

        assertThat(rotated.retrieve(credential(7, ciphertext))).isEqualTo(SECRET);
        assertThat(rotated.store(7, SECRET).ciphertext()).startsWith("v1.k2.");
    }

    @Test
    void whenCiphertextIsMovedToAnotherService_thenDecryptionFails() {
        EncryptedSecretStore store = store("k1", Map.of("k1", KEY_1));
        String ciphertext = store.store(7, SECRET).ciphertext();

        assertThatThrownBy(() -> store.retrieve(credential(8, ciphertext))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void whenMasterKeyIsMissingOrTooShort_thenStartupFails() {
        assertThatThrownBy(() -> store("k2", Map.of("k1", KEY_1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> store("k1", Map.of("k1", "c2hvcnQ="))).isInstanceOf(IllegalStateException.class);
    }

    private static EncryptedSecretStore store(String activeKeyId, Map<String, String> keys) {
        return new EncryptedSecretStore(new MasterKeyRing(new SecretsProperties(activeKeyId, keys)));
    }

    private static ServiceCredential credential(long serviceId, String ciphertext) {
        return ServiceCredential.hmac(serviceId, 1, new StoredSecret(null, ciphertext), Instant.EPOCH);
    }

    private static String key(byte value) {
        byte[] key = new byte[32];
        Arrays.fill(key, value);
        return Base64.getEncoder().encodeToString(key);
    }
}
