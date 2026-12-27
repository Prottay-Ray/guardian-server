package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.model.PublicationNote;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

// One entry of the history. There is no previous state for a new setting and no new state for a removed one.
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlowPublication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long flowId;

    private Long environmentId;

    // The setting may have been removed since.
    private Long settingId;

    @Embedded
    @AttributeOverride(name = "flowVersionId", column = @Column(name = "previous_version_id"))
    @AttributeOverride(
            name = "audienceIds",
            column = @Column(name = "previous_audience_ids", columnDefinition = "varchar(128)[]"))
    @AttributeOverride(name = "enforcementMode", column = @Column(name = "previous_enforcement_mode"))
    @AttributeOverride(name = "enabled", column = @Column(name = "previous_enabled"))
    private PublicationState previousState;

    @Embedded
    private PublicationState newState;

    private String comment;

    private Long publishedBy;
    private Long publishedByAgentId;

    private Instant publishedAt;

    public FlowPublication(
            FlowSetting setting, PublicationState previousState, PublicationState newState, PublicationNote note) {
        flowId = setting.getFlowId();
        environmentId = setting.getEnvironmentId();
        settingId = setting.getId();
        this.previousState = previousState;
        this.newState = newState;
        comment = note.comment();
        publishedBy = note.actorId();
        publishedByAgentId = note.agentTokenId();
        publishedAt = note.at();
    }

    /*
     * What to go back to when somebody cancels it, and null when there was nothing. Whoever made the flow less strict
     * after it meant what runs now too, so that stays.
     */
    public @Nullable PublicationState findStateToRestore(PublicationState current) {
        if (previousState == null || newState == null) {
            return null;
        }
        boolean isOtherMode = current.enforcementMode() != newState.enforcementMode();
        return new PublicationState(
                previousState.flowVersionId(),
                previousState.audienceIds(),
                isOtherMode
                        ? previousState.enforcementMode().orLessStrict(current.enforcementMode())
                        : previousState.enforcementMode(),
                previousState.enabled() && (current.enabled() || !newState.enabled()));
    }
}
