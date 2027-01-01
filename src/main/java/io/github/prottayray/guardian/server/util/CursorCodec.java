package io.github.prottayray.guardian.server.util;

import io.github.prottayray.guardian.server.exception.InvalidCursorException;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;

public final class CursorCodec {

    private CursorCodec() {}

    public static String encodeId(long id) {
        return encode(Long.toString(id));
    }

    public static long decodeId(@Nullable String cursor, long whenAbsent) {
        if (cursor == null || cursor.isBlank()) {
            return whenAbsent;
        }
        try {
            return Long.parseLong(decode(cursor));
        } catch (NumberFormatException exception) {
            throw new InvalidCursorException(exception);
        }
    }

    public static String encode(String value) {
        return Base64Url.encode(value.getBytes(StandardCharsets.UTF_8));
    }

    public static String decode(String cursor) {
        try {
            return new String(Base64Url.decode(cursor), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new InvalidCursorException(exception);
        }
    }
}
