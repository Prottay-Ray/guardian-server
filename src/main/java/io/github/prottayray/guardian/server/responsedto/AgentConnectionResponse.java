package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

@Schema(description = "What a program asks a person for")
public record AgentConnectionResponse(
        @Schema(description = "What the program calls itself. Everybody can choose any name. Null when it said nothing")
        @Nullable String clientName,

        @Schema(
                description =
                        "The host that vouches for the program, such as claude.ai. The deployment lists such hosts. "
                                + "Null when the program only described itself")
        @Nullable String clientHost,

        @Schema(description = "Where the person goes after the answer, and with them the access")
        String returnsTo,

        @Schema(description = "Whether that is a program on the computer of the person")
        boolean returnsToOwnComputer,

        @Schema(description = "Whether the program only asks for reading. Then it gets nothing more")
        boolean readOnly,

        @Schema(description = "Until when the person can answer")
        Instant expiresAt) {}
