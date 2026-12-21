package io.github.prottayray.guardian.server.enums;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.constant.StageFields;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ExpressionKind {
    REQUEST_MATCHER(StageFields.REQUEST_MATCHER, Set.of(CelVariables.REQUEST), true),
    LOOKUP_PARAMS(StageFields.LOOKUP_PARAMS, Set.of(CelVariables.REQUEST), false),
    INDEX_PARAMS(StageFields.INDEX_PARAMS, Set.of(CelVariables.CONTEXT), false),
    REQUEST_VALIDATOR(StageFields.REQUEST_VALIDATOR, Set.of(CelVariables.REQUEST, CelVariables.CONTEXT), true),
    RESPONSE_VALIDATOR(
            StageFields.RESPONSE_VALIDATOR,
            Set.of(CelVariables.REQUEST, CelVariables.RESPONSE, CelVariables.CONTEXT),
            true);

    private final String field;
    private final Set<String> variables;
    private final boolean predicate;
}
