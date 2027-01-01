package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.properties.SecretsProperties;
import io.github.prottayray.guardian.server.util.AesGcm;
import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.Hashing;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SecretEncryptionServiceTest {

    private static final String KEY_1 = key("1");
    private static final String KEY_2 = key("2");
    private static final byte[] SECRET = {1, 2, 3, 4};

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
        assertThatThrownBy(() -> encryption.decrypt(credential(7, 3, ciphertext.replaceFirst("v2", "v1"))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void whenSecretIsFromBeforeEnvironmentsWereBound_thenItStaysReadable() {
        SecretEncryptionService encryption = encryptionWith("k1", Map.of("k1", KEY_1));

        byte[] payload = AesGcm.encrypt(
                new SecretKeySpec(Base64.getDecoder().decode(KEY_1), "AES"),
                SECRET,
                "guardian:service:7".getBytes(StandardCharsets.UTF_8));

        assertThat(encryption.decrypt(credential(7, 1, "v1.k1." + Base64Url.encode(payload))))
                .isEqualTo(SECRET);
    }

    @Test
    void whenMasterKeyIsMissingOrTooShort_thenStartupFails() {
        assertThatThrownBy(() -> encryptionWith("k2", Map.of("k1", KEY_1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encryptionWith("k1", Map.of("k1", "")))
                .hasMessageContaining("Set GUARDIAN_MASTER_KEY");
        assertThatThrownBy(() -> encryptionWith("k1", Map.of("k1", "c2hvcnQ=")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encryptionWith("k1", Map.of("k1", "not Base64!")))
                .hasMessageContaining("Master key k1 is not valid Base64")
                .hasMessageNotContaining("not Base64!");
    }

    @Test
    void whenSecretCannotBeRead_thenErrorNamesTheCredentialAndNotTheContent() {
        SecretEncryptionService encryption = encryptionWith("k1", Map.of("k1", KEY_1));
        String ofOtherKey = encryptionWith("k2", Map.of("k2", KEY_2)).encrypt(7, 1, SECRET);

        assertUnreadable(encryption, ofOtherKey, "master key");
        assertUnreadable(encryption, "v3.k1.AAAA", "no readable ciphertext");
        assertUnreadable(encryption, "v2.k1.AAAA", "too short");
    }

    private static void assertUnreadable(SecretEncryptionService encryption, String ciphertext, String reason) {
        assertThatThrownBy(() -> encryption.decrypt(credential(7, 1, ciphertext)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(reason)
                .hasMessageNotContaining(ciphertext);
    }

    // guardian-java-sdk refuses the same ones.
    @Test
    void whenMasterKeyIsNotRandom_thenStartupFailsAndSaysHowToCreateOne() {
        byte[] counting = new byte[32];
        byte[] countingDown = new byte[32];
        byte[] fewDifferent = new byte[32];
        for (int index = 0; index < counting.length; index++) {
            counting[index] = (byte) (index + 120);
            countingDown[index] = (byte) (7 - 3 * index);
            fewDifferent[index] = (byte) (index * index % 15);
        }
        byte[] text = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII);
        byte[] limitsOfText = " ~Correct horse battery staple!?".getBytes(StandardCharsets.US_ASCII);
        for (byte[] weak : List.of(new byte[32], counting, countingDown, fewDifferent, text, limitsOfText)) {
            String encoded = Base64.getEncoder().encodeToString(weak);
            assertThatThrownBy(() -> encryptionWith("k1", Map.of("k1", encoded)))
                    .hasMessageContaining("Master key k1 is not random")
                    .hasMessageContaining("openssl rand -base64 32")
                    .hasMessageNotContaining(encoded);
        }
        assertThatThrownBy(() -> encryptionWith("k2", Map.of("k1", KEY_1, "k2", KEY_1)))
                .hasMessageContaining("Two master keys are the same");
    }

    // A random key also has some bytes that are text, but hardly ever only such ones.
    @ParameterizedTest
    @ValueSource(ints = {0x1F, 0x7F, 0x80, 0xFF})
    void whenOneByteOfMasterKeyIsNoText_thenKeyIsAccepted(int other) {
        for (int position : List.of(0, 31)) {
            byte[] key = "0123456789abcdefghijklmnopqrstuv".getBytes(StandardCharsets.US_ASCII);
            key[position] = (byte) other;
            String encoded = Base64.getEncoder().encodeToString(key);

            assertThatCode(() -> encryptionWith("k1", Map.of("k1", encoded))).doesNotThrowAnyException();
        }
    }

    private static SecretEncryptionService encryptionWith(String activeKeyId, Map<String, String> keys) {
        return new SecretEncryptionService(new MasterKeyRing(new SecretsProperties(activeKeyId, keys, List.of())));
    }

    private static ServiceCredential credential(long serviceId, long environmentId, String ciphertext) {
        return ServiceCredential.issue(serviceId, environmentId, ciphertext, Instant.EPOCH);
    }

    private static String key(String name) {
        return Base64.getEncoder()
                .encodeToString(HexFormat.of().parseHex(Hashing.sha256Hex(name.getBytes(StandardCharsets.UTF_8))));
    }
}
