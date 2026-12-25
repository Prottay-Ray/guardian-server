package io.github.prottayray.guardian.server.trial;

import java.util.List;
import java.util.stream.Stream;

// The first key is the variable. All others are names of fields, or positions in a list.
record FieldPath(List<Object> keys) {

    FieldPath with(Object key) {
        return new FieldPath(Stream.concat(keys.stream(), Stream.of(key)).toList());
    }

    String name() {
        StringBuilder name = new StringBuilder(keys.get(0).toString());
        for (Object key : keys.subList(1, keys.size())) {
            if (key instanceof String text) {
                name.append(text.matches("[A-Za-z_][A-Za-z0-9_]*") ? "." + text : "[\"" + text + "\"]");
            } else {
                name.append('[').append(key).append(']');
            }
        }
        return name.toString();
    }
}
