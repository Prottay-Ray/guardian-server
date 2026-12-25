package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.responsedto.AgentIssueResponse;
import io.github.prottayray.guardian.server.responsedto.CheckedFlowResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Names the stage of an issue as the agent does. A stage that is not in the map keeps its key.
public final class AgentIssueMapper {

    private AgentIssueMapper() {}

    public static CheckedFlowResponse toResponse(ValidationReport report, Map<UUID, String> agentKeys) {
        return new CheckedFlowResponse(
                report.isValid(), toIssues(report.errors(), agentKeys), toIssues(report.warnings(), agentKeys));
    }

    private static List<AgentIssueResponse> toIssues(List<ValidationIssue> issues, Map<UUID, String> agentKeys) {
        return issues.stream()
                .map(issue -> new AgentIssueResponse(
                        issue.code(),
                        issue.message(),
                        issue.stageKey() == null
                                ? null
                                : agentKeys.getOrDefault(
                                        issue.stageKey(), issue.stageKey().toString()),
                        issue.field()))
                .toList();
    }
}
