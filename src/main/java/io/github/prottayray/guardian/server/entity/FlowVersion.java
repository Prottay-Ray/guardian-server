package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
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

    private long revision;
    private boolean contextPropagationEnabled;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private EnforcementMode enforcementMode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private FlowVersionStatus status;

    private UUID editorSessionId;
    private Long editorRevision;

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

    private void apply(VersionContent content) {
        contextPropagationEnabled = content.graph().contextPropagationEnabled();
        enforcementMode = content.graph().enforcementMode();
        status = content.status();
        editorSessionId = content.editorSessionId();
        editorRevision = content.editorRevision();
    }
}
