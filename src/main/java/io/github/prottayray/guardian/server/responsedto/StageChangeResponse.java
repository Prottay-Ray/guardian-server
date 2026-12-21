package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.StageNode;
import java.util.List;
import java.util.UUID;

public record StageChangeResponse(UUID stageKey, List<String> changedFields, StageNode from, StageNode to) {}
