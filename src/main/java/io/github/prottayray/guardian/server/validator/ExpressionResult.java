package io.github.prottayray.guardian.server.validator;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/*
 * Groups map a name to its tuple size and are empty when only evaluation can determine them.
 * References are the variables and fields that the expression reads, such as "context" and "request.path".
 */
record ExpressionResult(
        List<String> errors, List<String> warnings, Optional<Map<String, Integer>> groups, Set<String> references) {

    static ExpressionResult valid() {
        return new ExpressionResult(List.of(), List.of(), Optional.empty(), Set.of());
    }

    static ExpressionResult withGroups(Map<String, Integer> groups) {
        return new ExpressionResult(List.of(), List.of(), Optional.of(groups), Set.of());
    }

    static ExpressionResult invalid(String message) {
        return invalid(List.of(message));
    }

    static ExpressionResult invalid(List<String> messages) {
        return new ExpressionResult(messages, List.of(), Optional.empty(), Set.of());
    }

    ExpressionResult reading(Set<String> newReferences) {
        return new ExpressionResult(errors, warnings, groups, newReferences);
    }

    ExpressionResult warning(List<String> newWarnings) {
        return new ExpressionResult(errors, newWarnings, groups, references);
    }

    boolean isValid() {
        return errors.isEmpty();
    }
}
