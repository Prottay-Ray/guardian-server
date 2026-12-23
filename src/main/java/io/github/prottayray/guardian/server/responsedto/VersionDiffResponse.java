package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.List;

public record VersionDiffResponse(
        List<String> changedSettings,
        List<StageNode> addedStages,
        List<StageNode> removedStages,
        List<StageChangeResponse> changedStages,
        List<Connector> addedConnectors,
        List<Connector> removedConnectors) {}
