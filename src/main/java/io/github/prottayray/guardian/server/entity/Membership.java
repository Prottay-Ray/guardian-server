package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@MappedSuperclass
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public abstract class Membership extends AuditableEntity {

    @Id
    private Long userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private AccessLevel accessLevel;

    protected Membership(long userId, AccessLevel accessLevel) {
        super();
        this.userId = userId;
        this.accessLevel = accessLevel;
    }

    public void changeAccessLevel(AccessLevel newAccessLevel) {
        accessLevel = newAccessLevel;
    }
}
