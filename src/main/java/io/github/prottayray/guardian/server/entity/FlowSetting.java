package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.NewRuns;
import io.github.prottayray.guardian.server.model.PublicationNote;
import io.github.prottayray.guardian.server.model.SettingPlan;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/*
 * What a flow does in an environment. Publishing means choosing the version; the mode, audiences and switch can change
 * without it.
 */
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

    @Embedded
    private SettingStart start;

    private long revision;

    private Long publishedBy;
    private @Nullable Long publishedByAgentId;

    private Instant publishedAt;

    private Long modifiedBy;
    private @Nullable Long modifiedByAgentId;

    private Instant modifiedAt;

    public FlowSetting(
            long flowId, long environmentId, PublicationState state, SettingPlan plan, PublicationNote note) {
        this.flowId = flowId;
        this.environmentId = environmentId;
        start = new SettingStart(plan.startedAt(), plan.waitingSince(), null);
        flowVersionId = state.flowVersionId();
        publishedBy = note.actorId();
        publishedByAgentId = note.agentTokenId();
        publishedAt = note.at();
        apply(state, plan, note);
    }

    public void change(PublicationState newState, SettingPlan plan, PublicationNote note) {
        revision++;
        start = start.plannedAnew(plan.startedAt(), plan.waitingSince());
        if (!newState.flowVersionId().equals(flowVersionId)) {
            flowVersionId = newState.flowVersionId();
            publishedBy = note.actorId();
            publishedByAgentId = note.agentTokenId();
            publishedAt = note.at();
        }
        apply(newState, plan, note);
    }

    public PublicationState getState() {
        // Those of a setting for the whole environment only say what they use until the start.
        List<String> audienceIds = find(SettingAudience.WHOLE_ENVIRONMENT).isPresent()
                ? List.of()
                : audiences.stream().map(SettingAudience::audienceId).sorted().toList();
        return new PublicationState(flowVersionId, audienceIds, enforcementMode, enabled);
    }

    public boolean isWaiting() {
        return start.isWaiting();
    }

    // For going back while the version waits. It is a change of its own, so somebody can cancel it when it waits too.
    public void cancel(PublicationState before, SettingPlan plan, PublicationNote note) {
        start = start.cancelled();
        change(before, plan, note);
    }

    // Nobody changed the setting, so whoever edits it at the moment has no conflict.
    public void startVersion(Instant now) {
        start = start.started(now);
        boolean isForAll = find(SettingAudience.WHOLE_ENVIRONMENT).isPresent();
        replaceAudiences(audiences.stream()
                .filter(audience -> !isForAll || audience.isWholeEnvironment())
                .map(audience -> audience.started(flowVersionId))
                .collect(Collectors.toSet()));
    }

    public void beganWith(long publicationId) {
        start = start.beganWith(publicationId);
    }

    // What the audience starts new runs with now. While the setting waits, the less strict mode applies.
    public Optional<NewRuns> findNewRuns(String audienceId) {
        return find(audienceId).map(audience -> {
            if (!isWaiting()) {
                return new NewRuns(flowVersionId, enforcementMode, audience.previousVersionId());
            }
            return audience.previousVersionId() == null
                    ? NewRuns.NONE
                    : new NewRuns(
                            audience.previousVersionId(),
                            enforcementMode.orLessStrict(audience.requiredPreviousMode()),
                            audience.fallbackVersionId());
        });
    }

    // What stays when the setting keeps its version: also the mode that a less strict one hides until the start.
    public Optional<NewRuns> findKeptRuns(String audienceId) {
        return isWaiting()
                ? find(audienceId)
                        .map(audience -> new NewRuns(
                                audience.previousVersionId(),
                                audience.previousEnforcementMode(),
                                audience.fallbackVersionId()))
                : findNewRuns(audienceId);
    }

    private Optional<SettingAudience> find(String audienceId) {
        return audiences.stream()
                .filter(audience -> audience.audienceId().equals(audienceId))
                .findFirst();
    }

    private void replaceAudiences(Set<SettingAudience> newAudiences) {
        audiences.retainAll(newAudiences);
        audiences.addAll(newAudiences);
    }

    private void apply(PublicationState state, SettingPlan plan, PublicationNote note) {
        enforcementMode = state.enforcementMode();
        enabled = state.enabled();
        replaceAudiences(plan.newRuns().entrySet().stream()
                .map(entry -> SettingAudience.planned(this, entry.getKey(), entry.getValue()))
                .collect(Collectors.toSet()));
        modifiedBy = note.actorId();
        modifiedByAgentId = note.agentTokenId();
        modifiedAt = note.at();
    }
}
