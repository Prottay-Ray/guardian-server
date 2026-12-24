package io.github.prottayray.guardian.server.util;

import java.security.SecureRandom;
import java.util.stream.Collectors;

public final class SecureRandomDigits {

    private static final int DECIMAL = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private SecureRandomDigits() {}

    public static String generate(int length) {
        return RANDOM.ints(length, 0, DECIMAL).mapToObj(Integer::toString).collect(Collectors.joining());
    }
}
