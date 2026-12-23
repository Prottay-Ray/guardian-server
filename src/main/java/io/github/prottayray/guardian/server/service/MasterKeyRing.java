package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.properties.SecretsProperties;
import io.github.prottayray.guardian.server.util.AesGcm;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class MasterKeyRing {

    @Getter
    private final String activeKeyId;

    private final Map<String, SecretKey> keys;

    public MasterKeyRing(SecretsProperties properties) {
        activeKeyId = properties.activeKeyId();
        keys = properties.keys().entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(
                        Map.Entry::getKey, entry -> decode(entry.getKey(), entry.getValue())));
        if (!keys.containsKey(activeKeyId)) {
            throw new IllegalStateException("No master key is configured for the active key ID " + activeKeyId);
        }
        log.info("Loaded {} master keys, {} is active", keys.size(), activeKeyId);
    }

    public SecretKey activeKey() {
        return keys.get(activeKeyId);
    }

    public Optional<SecretKey> find(String keyId) {
        return Optional.ofNullable(keys.get(keyId));
    }

    private static SecretKey decode(String keyId, String encoded) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Master key " + keyId + " is not valid Base64", exception);
        }
        if (keyId.contains(".") || key.length != AesGcm.KEY_BYTES) {
            throw new IllegalStateException(
                    "Master key " + keyId + " must be 32 bytes and its ID must not contain dots");
        }
        return new SecretKeySpec(key, "AES");
    }
}
