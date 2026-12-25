package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.model.PublicationNote;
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

    @Embedded
    private PublicationState state;

    private long revision;

    private Long publishedBy;

    private Instant publishedAt;

    private Long modifiedBy;

    private Instant modifiedAt;

    public FlowSetting(long flowId, long environmentId, PublicationState state, PublicationNote note) {
        this.flowId = flowId;
        this.environmentId = environmentId;
        apply(state, note);
    }

    public void change(PublicationState newState, PublicationNote note) {
        revision++;
        apply(newState, note);
    }

    private void apply(PublicationState newState, PublicationNote note) {
        if (state == null || !newState.flowVersionId().equals(state.flowVersionId())) {
            publishedBy = note.actorId();
            publishedAt = note.at();
        }
        state = newState;
        modifiedBy = note.actorId();
        modifiedAt = note.at();
    }
}
