package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.EnvironmentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class Environment extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private @Nullable String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(updatable = false)
    private EnvironmentType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private EntityStatus status;

    @Getter(lombok.AccessLevel.NONE)
    @Column(name = "protected")
    private boolean markedAsProtected;

    protected Environment(String name, @Nullable String description, EnvironmentType type) {
        super();
        this.name = name;
        this.description = description;
        this.type = type;
        status = EntityStatus.ACTIVE;
    }

    public static Environment staging(String name, @Nullable String description, boolean isProtected) {
        Environment environment = new Environment(name, description, EnvironmentType.STAGING);
        environment.protect(isProtected);
        return environment;
    }

    public boolean isProtected() {
        return type == EnvironmentType.PRODUCTION || markedAsProtected;
    }

    // An agent never has the level of a manager, so it never changes anything in a protected environment.
    public AccessLevel getPublishingLevel() {
        return isProtected() ? AccessLevel.MANAGER : AccessLevel.EDITOR;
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

    public final void protect(boolean isProtected) {
        markedAsProtected = isProtected;
    }

    public void changeStatus(EntityStatus newStatus) {
        status = newStatus;
    }
}
