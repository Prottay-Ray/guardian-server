package io.github.prottayray.guardian.server.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

// A field that changed. The values of personal data and long texts are left out.
public record AuditChange(
        String field, @Nullable String before, @Nullable String after) {

    public static final String DISPLAY_NAME = "displayName";
    public static final String EMAIL = "email";
    public static final String DESCRIPTION = "description";

    private static final Set<String> WITHOUT_VALUES = Set.of(DISPLAY_NAME, EMAIL, DESCRIPTION);

    public static List<AuditChange> between(Map<String, String> before, Map<String, String> after) {
        return Stream.concat(before.keySet().stream(), after.keySet().stream())
                .distinct()
                .sorted()
                .filter(field -> !Objects.equals(before.get(field), after.get(field)))
                .map(field -> WITHOUT_VALUES.contains(field)
                        ? new AuditChange(field, null, null)
                        : new AuditChange(field, before.get(field), after.get(field)))
                .toList();
    }
}
