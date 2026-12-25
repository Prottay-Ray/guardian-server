package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.MasterKeyStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A key that encrypts the secrets of services")
public record MasterKeyResponse(
        String id,

        @Schema(
                description =
                        "New secrets are encrypted with the ACTIVE key. This instance can read those of an OLD one, "
                                + "but not those of a LOST or MISSING one")
        MasterKeyStatus status,

        @Schema(description = "How many credentials that services can still use are encrypted with it")
        long credentials,

        @Schema(description = "Whether the key can be removed from the configuration of all instances")
        boolean removable) {}
