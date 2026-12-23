package io.github.prottayray.guardian.server.model;

import java.util.Map;

// Display names of the users who created or changed the rows of one response.
public record ActorNames(Map<Long, String> namesById) {

    public String of(Long userId) {
        return userId == null ? null : namesById.get(userId);
    }
}
