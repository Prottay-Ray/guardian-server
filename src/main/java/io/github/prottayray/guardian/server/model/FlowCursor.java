package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowSort;
import io.github.prottayray.guardian.server.exception.InvalidCursorException;
import io.github.prottayray.guardian.server.util.CursorCodec;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

// The position of a flow in a sorted list. The sort value is null for a flow without one, such as an unpublished flow.
public record FlowCursor(
        FlowOrder order, long flowId, @Nullable Object sortValue) {

    private static final String SEPARATOR = ":";
    private static final Pattern FORMAT = Pattern.compile(
            "(?<order>[A-Z_]+:[A-Z]+)" + SEPARATOR + "(?<flowId>\\d{1,18})" + SEPARATOR + "(?<sortValue>.*)",
            Pattern.DOTALL);

    // A cursor only makes sense in the order it was created for.
    public static FlowCursor decode(String cursor, FlowOrder order) {
        Matcher matcher = FORMAT.matcher(CursorCodec.decode(cursor));
        if (!matcher.matches() || !matcher.group("order").equals(prefix(order))) {
            throw new InvalidCursorException();
        }
        return new FlowCursor(
                order, Long.parseLong(matcher.group("flowId")), parse(matcher.group("sortValue"), order.sort()));
    }

    public String encode() {
        return CursorCodec.encode(
                String.join(SEPARATOR, prefix(order), Long.toString(flowId), Objects.toString(sortValue, "")));
    }

    private static String prefix(FlowOrder order) {
        return order.sort() + SEPARATOR + order.direction();
    }

    private static Object parse(String value, FlowSort sort) {
        if (value.isEmpty()) {
            return null;
        }
        try {
            return sort == FlowSort.NAME ? value : Instant.parse(value);
        } catch (DateTimeParseException exception) {
            throw new InvalidCursorException(exception);
        }
    }
}
