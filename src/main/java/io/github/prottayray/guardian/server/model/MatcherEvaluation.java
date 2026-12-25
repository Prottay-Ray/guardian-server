package io.github.prottayray.guardian.server.model;

import java.util.UUID;

public record MatcherEvaluation(UUID stageKey, Evaluation evaluation) {}
