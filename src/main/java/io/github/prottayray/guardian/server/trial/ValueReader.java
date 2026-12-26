package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.model.ExpressionRead;
import io.github.prottayray.guardian.server.model.LookupValues;
import io.github.prottayray.guardian.server.model.ValueGroup;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// Shows the values that an expression read, shortened so that the answer stays small.
final class ValueReader {

    private static final int LONGEST_TEXT = 500;
    private static final int LARGEST_VALUE = 2000;
    private static final int MOST_VALUES = 20;
    private static final Object MISSING = new Object();

    private ValueReader() {}

    static ExpressionRead read(FieldPath path, Map<String, ?> variables) {
        Object value = valueOf(path, variables);
        if (value == MISSING || value == ValueView.UNREADABLE) {
            return new ExpressionRead(path.name(), null, false, true);
        }
        if (value instanceof String text && text.length() > LONGEST_TEXT) {
            return new ExpressionRead(path.name(), text.substring(0, LONGEST_TEXT), true, false);
        }
        boolean isLarge = (value instanceof Map || value instanceof List) && !isReadable(value);
        return new ExpressionRead(path.name(), isLarge ? null : value, isLarge, false);
    }

    static @Nullable Object valueOf(FieldPath path, Map<String, ?> variables) {
        Object value = variables;
        for (Object key : path.keys()) {
            value = step(value, key);
        }
        return value;
    }

    static LookupValues shorten(LookupValues values) {
        return new LookupValues(
                values.groups().stream()
                        .map(group -> new ValueGroup(
                                group.name(),
                                group.values().stream()
                                        .limit(MOST_VALUES)
                                        .map(ValueReader::shorten)
                                        .toList()))
                        .toList(),
                values.problem(),
                values.reads());
    }

    private static Object shorten(Object value) {
        return value instanceof String text && text.length() > LONGEST_TEXT ? text.substring(0, LONGEST_TEXT) : value;
    }

    private static boolean isReadable(Object value) {
        return ValueView.weightOf(value) <= LARGEST_VALUE
                && !(value instanceof Map<?, ?> map && map.containsValue(ValueView.UNREADABLE));
    }

    private static @Nullable Object step(@Nullable Object container, Object key) {
        if (container instanceof Map<?, ?> map) {
            return map.containsKey(key) ? map.get(key) : MISSING;
        }
        if (container instanceof List<?> list && key instanceof Long index) {
            return index >= 0 && index < list.size() ? list.get(index.intValue()) : MISSING;
        }
        return MISSING;
    }
}
