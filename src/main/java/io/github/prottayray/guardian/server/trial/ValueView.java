package io.github.prottayray.guardian.server.trial;

import dev.cel.common.values.NullValue;
import java.math.BigInteger;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/*
 * Shows values to CEL one at a time, as the SDK does. So a number that CEL cannot use or a body that cannot be read
 * only is an error for an expression that needs it.
 */
final class ValueView {

    // Stands for a value that cannot be read.
    static final Object UNREADABLE = new Object();

    // Comparing two short values takes about as long as searching in this many characters.
    private static final long WEIGHT_OF_VALUE = 8;

    private ValueView() {}

    static Object of(@Nullable Object value) {
        if (value == null) {
            return NullValue.NULL_VALUE;
        }
        if (value == UNREADABLE || value instanceof BigInteger) {
            throw new UnreadableValueException();
        }
        if (value instanceof Map<?, ?> map) {
            return new MapView(map);
        }
        return value instanceof List<?> list ? new ListView(list) : value;
    }

    // About how much work it is to go through the value.
    static long weightOf(@Nullable Object value) {
        if (value instanceof CharSequence text) {
            return WEIGHT_OF_VALUE + text.length();
        }
        if (value instanceof View view) {
            return weightOf(view.source());
        }
        if (value instanceof Map<?, ?> map) {
            return WEIGHT_OF_VALUE + weightOfAll(map.keySet()) + weightOfAll(map.values());
        }
        return value instanceof Collection<?> collection ? WEIGHT_OF_VALUE + weightOfAll(collection) : WEIGHT_OF_VALUE;
    }

    private static long weightOfAll(Collection<?> values) {
        long weight = 0;
        for (Object value : values) {
            weight += weightOf(value);
        }
        return weight;
    }

    @FunctionalInterface
    private interface View {
        // What is behind the view, where nothing is an error.
        Object source();
    }

    private static final class MapView extends AbstractMap<Object, Object> implements View {

        private final Map<?, ?> values;

        MapView(Map<?, ?> values) {
            super();
            this.values = values;
        }

        @Override
        public Object source() {
            return values;
        }

        @Override
        public @Nullable Object get(Object key) {
            return values.containsKey(key) ? of(values.get(key)) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return values.containsKey(key);
        }

        @Override
        public Set<Entry<Object, Object>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<Object, Object>> iterator() {
                    return values.entrySet().stream()
                            .map(entry -> Map.<Object, Object>entry(entry.getKey(), of(entry.getValue())))
                            .iterator();
                }

                @Override
                public int size() {
                    return values.size();
                }
            };
        }
    }

    private static final class ListView extends AbstractList<Object> implements View {

        private final List<?> values;

        ListView(List<?> values) {
            super();
            this.values = values;
        }

        @Override
        public Object source() {
            return values;
        }

        @Override
        public Object get(int index) {
            return of(values.get(index));
        }

        @Override
        public int size() {
            return values.size();
        }
    }
}
