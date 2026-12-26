package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.model.VersionContent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlowVersion extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long flowId;

    @Column(updatable = false)
    private int version;

    /*
     * How SDKs and runs name the version. A restored database can have an earlier state of a draft, so the ID is only
     * final when nothing can change any more.
     */
    private UUID randomId = UUID.randomUUID();

    private long revision;
    private boolean contextPropagationEnabled;

    private boolean sharesRequests;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private FlowVersionStatus status;

    // The editing session that wrote this version last. Together with its edit revision, a repeated save is recognised.
    private UUID savedBySessionId;
    private Long savedEditRevision;

    // The coding agent that saved this version last, also when a person did so afterwards.
    private Long lastAgentId;

    // Set only when the last save was the one of the agent.
    private Long modifiedByAgentId;

    public FlowVersion(long flowId, int version, VersionContent content) {
        super();
        this.flowId = flowId;
        this.version = version;
        apply(content);
    }

    public boolean isFinalized() {
        return status == FlowVersionStatus.FINALIZED;
    }

    public void revise(VersionContent content) {
        revision++;
        apply(content);
    }

    public void finish() {
        status = FlowVersionStatus.FINALIZED;
        randomId = UUID.randomUUID();
    }

    private void apply(VersionContent content) {
        contextPropagationEnabled = content.graph().contextPropagationEnabled();
        sharesRequests = content.graph().sharesRequests();
        status = FlowVersionStatus.DRAFT;
        savedBySessionId = content.sessionId();
        savedEditRevision = content.editRevision();
        modifiedByAgentId = content.agentTokenId();
        if (modifiedByAgentId != null) {
            lastAgentId = modifiedByAgentId;
        }
    }
}
