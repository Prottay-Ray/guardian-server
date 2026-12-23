package io.github.prottayray.guardian.server.util;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class AesGcm {

    public static final int KEY_BYTES = 32;

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private AesGcm() {}

    // The result is the nonce followed by the ciphertext and its tag.
    public static byte[] encrypt(SecretKey key, byte[] plaintext, byte[] associatedData) {
        byte[] nonce = SecureRandomBytes.generate(NONCE_BYTES);
        byte[] ciphertext = transform(Cipher.ENCRYPT_MODE, key, nonce, plaintext, associatedData);
        return ByteBuffer.allocate(nonce.length + ciphertext.length)
                .put(nonce)
                .put(ciphertext)
                .array();
    }

    public static byte[] decrypt(SecretKey key, byte[] payload, byte[] associatedData) {
        if (payload.length < NONCE_BYTES) {
            throw new IllegalStateException("The encrypted payload is too short");
        }
        byte[] nonce = Arrays.copyOfRange(payload, 0, NONCE_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(payload, NONCE_BYTES, payload.length);
        return transform(Cipher.DECRYPT_MODE, key, nonce, ciphertext, associatedData);
    }

    private static byte[] transform(int mode, SecretKey key, byte[] nonce, byte[] input, byte[] associatedData) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData);
            return cipher.doFinal(input);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Encryption or decryption failed", exception);
        }
    }
}
