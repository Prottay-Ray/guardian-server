package io.github.prottayray.guardian.server.model;

import java.util.Map;
import org.jspecify.annotations.Nullable;

public record ActorNames(Map<Long, String> namesById, Map<Long, String> agentNamesById) {

    public @Nullable String of(@Nullable Long userId) {
        return userId == null ? null : namesById.get(userId);
    }

    public @Nullable String ofAgent(@Nullable Long tokenId) {
        return tokenId == null ? null : agentNamesById.get(tokenId);
    }
}
