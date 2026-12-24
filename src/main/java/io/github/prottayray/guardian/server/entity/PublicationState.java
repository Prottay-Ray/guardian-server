package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// What a flow does in an environment. Without audiences it applies to the whole environment.
@Embeddable
public record PublicationState(
        Long flowVersionId,

        @JdbcTypeCode(SqlTypes.ARRAY) @Column(columnDefinition = "varchar(128)[]")
        List<String> audienceIds,

        @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
        EnforcementMode enforcementMode,

        Boolean enabled) {

    public boolean coversWholeEnvironment() {
        return audienceIds.isEmpty();
    }
}
