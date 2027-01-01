package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.AgentResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import org.jspecify.annotations.Nullable;

public final class AgentMapper {

    private AgentMapper() {}

    public static @Nullable AgentResponse toResponse(@Nullable Long tokenId, ActorNames names) {
        return tokenId == null ? null : new AgentResponse(tokenId, Lookup.require(names.agentNamesById(), tokenId));
    }
}
