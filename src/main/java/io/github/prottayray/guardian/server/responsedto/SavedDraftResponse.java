package io.github.prottayray.guardian.server.responsedto;

import java.util.Map;

public record SavedDraftResponse(
        VersionResponse version, Map<String, String> stageKeys, CheckedFlowResponse validation, String consoleUrl) {}
