package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// Checks and converts what an application would store. The SDK refuses the same values.
final class ContextReader {

    private static final int MAX_DEPTH = 20;

    private ContextReader() {}

    static Map<String, Object> read(Map<String, Object> values) {
        Map<String, Object> stored = new LinkedHashMap<>();
        values.forEach((key, value) -> stored.put(key, convert(key, value, 0)));
        return stored;
    }

    private static Object convert(String key, @Nullable Object value, int depth) {
        if (value == null || value instanceof BigInteger || depth > MAX_DEPTH) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST,
                    "An application cannot store this value for \"" + key
                            + "\". It is or contains null, a whole number "
                            + "that needs more than 64 bits, or more than " + MAX_DEPTH + " levels");
        }
        if (value instanceof Integer number) {
            return number.longValue();
        }
        if (value instanceof List<?> list) {
            return list.stream()
                    .map(element -> convert(key, element, depth + 1))
                    .toList();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> entries = new LinkedHashMap<>();
            map.forEach((name, entry) -> entries.put(String.valueOf(name), convert(key, entry, depth + 1)));
            return entries;
        }
        return value;
    }
}
