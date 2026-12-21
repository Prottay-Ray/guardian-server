package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.exception.InvalidCursorException;
import io.github.prottayray.guardian.server.util.CursorCodec;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record SnapshotCursor(String snapshotId, long afterVersionId) {

    private static final String SEPARATOR = ":";
    private static final Pattern FORMAT = Pattern.compile("([0-9a-f]+)" + SEPARATOR + "(\\d{1,18})");

    public static SnapshotCursor decode(String cursor) {
        Matcher matcher = FORMAT.matcher(CursorCodec.decode(cursor));
        if (!matcher.matches()) {
            throw new InvalidCursorException();
        }
        return new SnapshotCursor(matcher.group(1), Long.parseLong(matcher.group(2)));
    }

    public String encode() {
        return CursorCodec.encode(snapshotId + SEPARATOR + afterVersionId);
    }
}
