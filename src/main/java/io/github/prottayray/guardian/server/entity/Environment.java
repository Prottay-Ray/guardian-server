package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.EnvironmentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Environment extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(updatable = false)
    private EnvironmentType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private EntityStatus status;

    protected Environment(String name, String description, EnvironmentType type) {
        super();
        this.name = name;
        this.description = description;
        this.type = type;
        status = EntityStatus.ACTIVE;
    }

    public static Environment staging(String name, String description) {
        return new Environment(name, description, EnvironmentType.STAGING);
    }

    public boolean isActive() {
        return status == EntityStatus.ACTIVE;
    }

    public boolean isFixed() {
        return type != EnvironmentType.STAGING;
    }

    public void rename(String newName) {
        name = newName;
    }

    public void describe(String newDescription) {
        description = newDescription;
    }

    public void changeStatus(EntityStatus newStatus) {
        status = newStatus;
    }
}
