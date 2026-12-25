package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.util.AesGcm;
import io.github.prottayray.guardian.server.util.Base64Url;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.SecretKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Ciphertext format: v1.<master key id>.<base64url(nonce || ciphertext || tag)>
 * The service ID is authenticated, so a ciphertext copied to another service cannot be decrypted.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SecretEncryptionService {

    private static final String VERSION = "v1";
    private static final Pattern FORMAT = Pattern.compile(VERSION + "\\.([^.]+)\\.([^.]+)");

    private final MasterKeyRing masterKeys;

    public String encrypt(long serviceId, byte[] secret) {
        byte[] payload = AesGcm.encrypt(masterKeys.activeKey(), secret, associatedData(serviceId));
        String ciphertext = String.join(".", VERSION, masterKeys.getActiveKeyId(), Base64Url.encode(payload));
        log.debug("Encrypted a secret of service {} with master key {}", serviceId, masterKeys.getActiveKeyId());
        return ciphertext;
    }

    public byte[] decrypt(ServiceCredential credential) {
        Matcher parts = read(credential);
        SecretKey key = masterKeys
                .find(parts.group(1))
                .orElseThrow(() -> new IllegalStateException(
                        "The master key of credential " + credential.getId() + " is not configured"));
        return AesGcm.decrypt(key, Base64Url.decode(parts.group(2)), associatedData(credential.getServiceId()));
    }

    public String keyIdOf(ServiceCredential credential) {
        return read(credential).group(1);
    }

    public boolean hasKeyOf(ServiceCredential credential) {
        return masterKeys.find(keyIdOf(credential)).isPresent();
    }

    // Tries it, because another key can be configured under the same ID.
    public boolean isReadable(ServiceCredential credential) {
        if (!hasKeyOf(credential)) {
            return false;
        }
        try {
            decrypt(credential);
            return true;
        } catch (IllegalStateException exception) {
            log.debug("Credential {} cannot be decrypted", credential.getId());
            return false;
        }
    }

    private static Matcher read(ServiceCredential credential) {
        Matcher matcher = FORMAT.matcher(credential.getSecretCiphertext());
        if (!matcher.matches()) {
            throw new IllegalStateException("Credential " + credential.getId() + " has no readable ciphertext");
        }
        return matcher;
    }

    private static byte[] associatedData(long serviceId) {
        return ("guardian:service:" + serviceId).getBytes(StandardCharsets.UTF_8);
    }
}
