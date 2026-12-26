package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.InstanceProblem;
import io.github.prottayray.guardian.server.responsedto.InstanceProblemResponse;
import java.util.List;

public final class InstanceProblemMapper {

    private InstanceProblemMapper() {}

    public static List<InstanceProblemResponse> toResponses(List<InstanceProblem> problems) {
        return problems.stream()
                .map(problem -> new InstanceProblemResponse(
                        problem.code(),
                        problem.stageKey(),
                        problem.stageName(),
                        problem.instances(),
                        problem.usesOlderVersion()))
                .toList();
    }
}
