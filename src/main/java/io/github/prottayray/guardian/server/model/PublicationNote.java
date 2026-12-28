package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record PublicationNote(
        long actorId,
        @Nullable Long agentTokenId,
        Instant at,
        @Nullable String comment) {}
