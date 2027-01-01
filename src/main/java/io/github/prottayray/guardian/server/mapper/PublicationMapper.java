package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationStateResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class PublicationMapper {

    private PublicationMapper() {}

    public static PublicationState toState(PublishRequest request) {
        return toState(request.versionId(), request.audienceIds(), request.enforcementMode(), request.enabled());
    }

    public static PublicationState toState(UpdateSettingRequest request) {
        return toState(request.versionId(), request.audienceIds(), request.enforcementMode(), request.enabled());
    }

    public static FlowSettingResponse toResponse(
            FlowSetting setting, Map<Long, Integer> versionNumbers, ActorNames names, Instant now) {
        PublicationState state = setting.getState();
        return new FlowSettingResponse(
                setting.getId(),
                setting.getEnvironmentId(),
                state.audienceIds(),
                state.flowVersionId(),
                Lookup.require(versionNumbers, state.flowVersionId()),
                state.enforcementMode(),
                state.enabled(),
                setting.getRevision(),
                SettingStartMapper.toResponse(setting, versionNumbers, now),
                setting.getPublishedBy(),
                names.of(setting.getPublishedBy()),
                AgentMapper.toResponse(setting.getPublishedByAgentId(), names),
                setting.getPublishedAt(),
                setting.getModifiedBy(),
                names.of(setting.getModifiedBy()),
                AgentMapper.toResponse(setting.getModifiedByAgentId(), names),
                setting.getModifiedAt());
    }

    public static PublicationResponse toResponse(
            FlowPublication publication, Map<Long, Integer> versionNumbers, ActorNames names) {
        return new PublicationResponse(
                publication.getId(),
                publication.getEnvironmentId(),
                publication.getSettingId(),
                toResponse(publication.getPreviousState(), versionNumbers),
                toResponse(publication.getNewState(), versionNumbers),
                publication.getComment(),
                publication.getPublishedBy(),
                Lookup.require(names.namesById(), publication.getPublishedBy()),
                AgentMapper.toResponse(publication.getPublishedByAgentId(), names),
                publication.getPublishedAt());
    }

    public static @Nullable PublicationStateResponse toResponse(
            @Nullable PublicationState state, Map<Long, Integer> versionNumbers) {
        if (state == null) {
            return null;
        }
        return new PublicationStateResponse(
                state.audienceIds(),
                state.flowVersionId(),
                Lookup.require(versionNumbers, state.flowVersionId()),
                state.enforcementMode(),
                state.enabled());
    }

    // Sorted and without duplicates, so that equal lists compare as equal.
    private static PublicationState toState(
            long versionId, List<String> audienceIds, EnforcementMode mode, boolean enabled) {
        return new PublicationState(
                versionId, audienceIds.stream().distinct().sorted().toList(), mode, enabled);
    }
}
