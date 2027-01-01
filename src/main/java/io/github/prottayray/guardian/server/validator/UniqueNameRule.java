package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.util.Texts;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// Logs, metrics and tests name a stage, so nobody could tell two with the same name apart.
final class UniqueNameRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        check(context.stages(), issues);
    }

    static void check(List<StageNode> stages, IssueCollector issues) {
        Map<String, List<StageNode>> stagesByName = stages.stream()
                .collect(Collectors.groupingBy(
                        stage -> Texts.toComparable(stage.requiredName()), LinkedHashMap::new, Collectors.toList()));
        stagesByName.values().stream()
                .filter(sameName -> sameName.size() > 1)
                .flatMap(List::stream)
                .forEach(stage -> issues.error(
                        IssueCode.DUPLICATE_NAME,
                        stage,
                        StageFields.NAME,
                        "Another stage is also called \"" + stage.requiredName().strip()
                                + "\". Give each stage a name of its "
                                + "own, because logs, metrics and tests use it. Upper and lower case make no "
                                + "difference"));
    }
}
