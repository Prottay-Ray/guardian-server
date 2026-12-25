package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

// Who changed a setting, when, and optionally why.
public record PublicationNote(
        long actorId,
        @Nullable Long agentTokenId,
        Instant at,
        @Nullable String comment) {}
