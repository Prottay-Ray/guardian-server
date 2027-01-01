package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.MasterKeyStatus;
import io.github.prottayray.guardian.server.properties.SecretsProperties;
import io.github.prottayray.guardian.server.util.AesGcm;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class MasterKeyRing {

    private static final String HINT = ". Create one with: openssl rand -base64 32";
    // A random key has fewer different bytes with a probability below 2^-50.
    private static final int LEAST_DIFFERENT_BYTES = 16;

    @Getter
    private final String activeKeyId;

    private final Map<String, SecretKey> keys;
    private final Set<String> lostKeys;

    public MasterKeyRing(SecretsProperties properties) {
        activeKeyId = properties.activeKeyId();
        keys = properties.keys().entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(
                        Map.Entry::getKey, entry -> decode(entry.getKey(), entry.getValue())));
        lostKeys = Set.copyOf(properties.lostKeys());
        requireDifferentKeys(keys);
        if (keys.isEmpty()) {
            throw new IllegalStateException(
                    "No master key is configured. Set GUARDIAN_MASTER_KEY to the Base64 of 32 random bytes" + HINT);
        }
        if (!keys.containsKey(activeKeyId)) {
            throw new IllegalStateException("No master key is configured for the active key ID " + activeKeyId
                    + ". The configured IDs are " + new TreeSet<>(keys.keySet()));
        }
        log.info("Loaded {} master keys, {} is active", keys.size(), activeKeyId);
    }

    public SecretKey activeKey() {
        return Lookup.require(keys, activeKeyId);
    }

    public Set<String> ids() {
        return new TreeSet<>(keys.keySet());
    }

    public MasterKeyStatus statusOf(String keyId) {
        if (keyId.equals(activeKeyId)) {
            return MasterKeyStatus.ACTIVE;
        }
        if (keys.containsKey(keyId)) {
            return MasterKeyStatus.OLD;
        }
        return lostKeys.contains(keyId) ? MasterKeyStatus.LOST : MasterKeyStatus.MISSING;
    }

    public Optional<SecretKey> find(String keyId) {
        return Optional.ofNullable(keys.get(keyId));
    }

    private static SecretKey decode(String keyId, String encoded) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Master key " + keyId + " is not valid Base64" + HINT, exception);
        }
        if (keyId.contains(".") || key.length != AesGcm.KEY_BYTES) {
            throw new IllegalStateException(
                    "Master key " + keyId + " must be 32 bytes and its ID must not contain dots" + HINT);
        }
        if (!isRandom(key)) {
            throw new IllegalStateException("Master key " + keyId + " is not random, so anybody could guess it" + HINT);
        }
        return new SecretKeySpec(key, "AES");
    }

    // The same rules as in guardian-java-sdk. Examples and tests often repeat one byte, count, or are readable text.
    private static boolean isRandom(byte[] key) {
        IntStream positions = IntStream.range(0, key.length);
        boolean isSequence = IntStream.range(1, key.length)
                .allMatch(index -> (byte) (key[index] - key[index - 1]) == (byte) (key[1] - key[0]));
        boolean isText = IntStream.range(0, key.length).allMatch(index -> key[index] >= ' ' && key[index] <= '~');
        return !isSequence
                && !isText
                && positions.map(index -> key[index]).distinct().count() >= LEAST_DIFFERENT_BYTES;
    }

    // Otherwise somebody would believe that they had replaced a key.
    private static void requireDifferentKeys(Map<String, SecretKey> keys) {
        if (Set.copyOf(keys.values()).size() < keys.size()) {
            throw new IllegalStateException("Two master keys are the same. Each ID needs its own key" + HINT);
        }
    }
}
