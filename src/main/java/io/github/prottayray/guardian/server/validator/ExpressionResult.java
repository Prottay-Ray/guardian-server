package io.github.prottayray.guardian.server.validator;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/*
 * Groups map a name to its tuple size and are empty when only evaluation can determine them.
 * References are the variables and fields that the expression reads, such as "context" and "request.path".
 */
record ExpressionResult(List<String> errors, Optional<Map<String, Integer>> groups, Set<String> references) {

    static ExpressionResult valid() {
        return new ExpressionResult(List.of(), Optional.empty(), Set.of());
    }

    static ExpressionResult withGroups(Map<String, Integer> groups) {
        return new ExpressionResult(List.of(), Optional.of(groups), Set.of());
    }

    static ExpressionResult invalid(String message) {
        return invalid(List.of(message));
    }

    static ExpressionResult invalid(List<String> messages) {
        return new ExpressionResult(messages, Optional.empty(), Set.of());
    }

    ExpressionResult reading(Set<String> newReferences) {
        return new ExpressionResult(errors, groups, newReferences);
    }

    boolean isValid() {
        return errors.isEmpty();
    }
}
