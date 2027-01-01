package io.github.prottayray.guardian.server.util;

import java.util.Map;

public final class Lookup {

    private Lookup() {}

    // For a map that has every key which is asked for. The compiler cannot know that, and a missing one is a mistake.
    public static <K, V> V require(Map<K, V> map, K key) {
        V value = map.get(key);
        if (value == null) {
            throw new IllegalStateException("Nothing was loaded for " + key);
        }
        return value;
    }
}
