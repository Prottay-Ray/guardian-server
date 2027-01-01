package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "service")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ManagedService extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private String name;

    private @Nullable String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private EntityStatus status;

    private long credentialRotationGracePeriodMs;

    public ManagedService(String name, @Nullable String description, long credentialRotationGracePeriodMs) {
        super();
        this.name = name;
        this.description = description;
        this.credentialRotationGracePeriodMs = credentialRotationGracePeriodMs;
        status = EntityStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == EntityStatus.ACTIVE;
    }

    public void describe(String newDescription) {
        description = newDescription;
    }

    public void changeStatus(EntityStatus newStatus) {
        status = newStatus;
    }

    public void changeRotationGracePeriod(long gracePeriodMs) {
        credentialRotationGracePeriodMs = gracePeriodMs;
    }
}
