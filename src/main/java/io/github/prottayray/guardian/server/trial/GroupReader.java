package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.LookupProblem;
import io.github.prottayray.guardian.server.model.ExpressionRead;
import io.github.prottayray.guardian.server.model.LookupValues;
import io.github.prottayray.guardian.server.model.ValueGroup;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

// Reads what lookup or index parameters returned. The SDK refuses the same results.
final class GroupReader {

    // Each group is a question to Redis, and a caller could send many of them.
    private static final int MAX_GROUPS = 10;

    private GroupReader() {}

    // The result is null when the expression failed.
    static LookupValues read(@Nullable Object result, List<ExpressionRead> reads) {
        try {
            LookupProblem problem = findProblem(result);
            List<ValueGroup> groups = problem == null ? groupsOf((Map<?, ?>) result) : List.of();
            return new LookupValues(groups, problem, reads);
        } catch (UnreadableValueException exception) {
            return new LookupValues(List.of(), LookupProblem.UNSUPPORTED_VALUE, reads);
        }
    }

    private static @Nullable LookupProblem findProblem(@Nullable Object result) {
        if (result == null) {
            return LookupProblem.EXPRESSION_FAILED;
        }
        if (!(result instanceof Map<?, ?> groups) || groups.isEmpty()) {
            return LookupProblem.NO_GROUPS;
        }
        if (groups.size() > MAX_GROUPS) {
            return LookupProblem.TOO_MANY_GROUPS;
        }
        return groups.entrySet().stream()
                .flatMap(GroupReader::findProblems)
                .findFirst()
                .orElse(null);
    }

    private static Stream<LookupProblem> findProblems(Map.Entry<?, ?> group) {
        if (!(group.getKey() instanceof String)) {
            return Stream.of(LookupProblem.UNSUPPORTED_VALUE);
        }
        return group.getValue() instanceof List<?> values && !values.isEmpty()
                ? values.stream().map(GroupReader::findProblemOf).filter(Objects::nonNull)
                : Stream.of(LookupProblem.EMPTY_GROUP);
    }

    private static @Nullable LookupProblem findProblemOf(@Nullable Object value) {
        // Many runs would have an empty text, and none of them is the one that somebody means.
        if (value instanceof String text) {
            return text.isEmpty() ? LookupProblem.EMPTY_TEXT : null;
        }
        return value instanceof Long || value instanceof Boolean ? null : LookupProblem.UNSUPPORTED_VALUE;
    }

    private static List<ValueGroup> groupsOf(Map<?, ?> groups) {
        return groups.entrySet().stream()
                .map(group -> new ValueGroup((String) group.getKey(), List.copyOf((List<?>) group.getValue())))
                .toList();
    }
}
