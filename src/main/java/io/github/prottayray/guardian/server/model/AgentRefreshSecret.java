package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.Hashing;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * With this, a program gets its next token. Each one works once. The first part stays the same, so whoever sends a used
 * one is recognised without a list of all of them.
 */
public record AgentRefreshSecret(String family, String part) {

    private static final String PREFIX = "guardian_refresh_";
    private static final int BYTES = 32;
    private static final Pattern FORM = Pattern.compile(PREFIX + "([A-Za-z0-9_-]{43})\\.([A-Za-z0-9_-]{43})");

    public static AgentRefreshSecret generate() {
        return new AgentRefreshSecret(randomPart(), randomPart());
    }

    public static Optional<AgentRefreshSecret> parse(String value) {
        Matcher parts = FORM.matcher(value);
        return parts.matches() ? Optional.of(new AgentRefreshSecret(parts.group(1), parts.group(2))) : Optional.empty();
    }

    public AgentRefreshSecret next() {
        return new AgentRefreshSecret(family, randomPart());
    }

    public String value() {
        return PREFIX + family + "." + part;
    }

    public String familyHash() {
        return Hashing.sha256Hex(family);
    }

    public String hash() {
        return Hashing.sha256Hex(value());
    }

    @Override
    public String toString() {
        return "AgentRefreshSecret[hidden]";
    }

    private static String randomPart() {
        return Base64Url.encode(SecureRandomBytes.generate(BYTES));
    }
}
