package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.model.FlowSelection;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.JoinColumn;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

// The flows that a token covers. When what the person chose was deleted, that is nothing, and not everything.
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AgentReach {

    private boolean allFlows;

    @ElementCollection
    @CollectionTable(name = "agent_token_project", joinColumns = @JoinColumn(name = "token_id"))
    @Column(name = "project_id")
    private Set<Long> projectIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "agent_token_flow", joinColumns = @JoinColumn(name = "token_id"))
    @Column(name = "flow_id")
    private Set<Long> flowIds = new HashSet<>();

    public AgentReach(@Nullable FlowSelection selection) {
        allFlows = selection == null;
        if (selection != null) {
            projectIds.addAll(selection.projectIds());
            flowIds.addAll(selection.flowIds());
        }
    }

    public @Nullable FlowSelection toSelection() {
        return allFlows ? null : new FlowSelection(projectIds, flowIds);
    }
}
