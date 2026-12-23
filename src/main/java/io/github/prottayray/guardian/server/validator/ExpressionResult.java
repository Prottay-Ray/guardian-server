package io.github.prottayray.guardian.server.validator;

import java.util.List;
import java.util.Map;
import java.util.Optional;

// Groups map a name to its tuple size and are empty when only evaluation can determine them.
record ExpressionResult(List<String> errors, Optional<Map<String, Integer>> groups) {

    static ExpressionResult valid() {
        return new ExpressionResult(List.of(), Optional.empty());
    }

    static ExpressionResult withGroups(Map<String, Integer> groups) {
        return new ExpressionResult(List.of(), Optional.of(groups));
    }

    static ExpressionResult invalid(String message) {
        return invalid(List.of(message));
    }

    static ExpressionResult invalid(List<String> messages) {
        return new ExpressionResult(messages, Optional.empty());
    }

    boolean isValid() {
        return errors.isEmpty();
    }
}
