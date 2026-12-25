package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.PublicationNote;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// What a flow does in an environment. Publishing means choosing the version; the mode, audiences and switch can change
// without it.
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlowSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long flowId;

    @Column(updatable = false)
    private Long environmentId;

    private Long flowVersionId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private EnforcementMode enforcementMode;

    private boolean enabled;

    @ElementCollection
    @CollectionTable(name = "flow_setting_audience", joinColumns = @JoinColumn(name = "setting_id"))
    private Set<SettingAudience> audiences = new HashSet<>();

    private long revision;

    private Long publishedBy;
    private Long publishedByAgentId;

    private Instant publishedAt;

    private Long modifiedBy;
    private Long modifiedByAgentId;

    private Instant modifiedAt;

    public FlowSetting(
            long flowId,
            long environmentId,
            PublicationState state,
            Collection<SettingAudience> audiences,
            PublicationNote note) {
        this.flowId = flowId;
        this.environmentId = environmentId;
        apply(state, audiences, note);
    }

    public void change(PublicationState newState, Collection<SettingAudience> newAudiences, PublicationNote note) {
        revision++;
        apply(newState, newAudiences, note);
    }

    public PublicationState getState() {
        List<String> audienceIds = audiences.stream()
                .map(SettingAudience::audienceId)
                .filter(audienceId -> !SettingAudience.WHOLE_ENVIRONMENT.equals(audienceId))
                .sorted()
                .toList();
        return new PublicationState(flowVersionId, audienceIds, enforcementMode, enabled);
    }

    // From then on, everyone the setting is for starts new runs with its version.
    public Instant getEffectiveAt() {
        return audiences.stream()
                .map(SettingAudience::effectiveAt)
                .max(Instant::compareTo)
                .orElse(publishedAt);
    }

    private void apply(PublicationState state, Collection<SettingAudience> newAudiences, PublicationNote note) {
        if (!state.flowVersionId().equals(flowVersionId)) {
            publishedBy = note.actorId();
            publishedByAgentId = note.agentTokenId();
            publishedAt = note.at();
        }
        flowVersionId = state.flowVersionId();
        enforcementMode = state.enforcementMode();
        enabled = state.enabled();
        audiences.retainAll(newAudiences);
        audiences.addAll(newAudiences);
        modifiedBy = note.actorId();
        modifiedByAgentId = note.agentTokenId();
        modifiedAt = note.at();
    }
}
