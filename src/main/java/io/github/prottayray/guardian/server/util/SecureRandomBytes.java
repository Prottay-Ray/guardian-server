package io.github.prottayray.guardian.server.util;

import java.security.SecureRandom;

public final class SecureRandomBytes {

    private static final SecureRandom RANDOM = new SecureRandom();

    private SecureRandomBytes() {}

    public static byte[] generate(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
