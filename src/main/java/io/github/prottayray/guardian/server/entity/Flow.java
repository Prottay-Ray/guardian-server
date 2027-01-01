package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.FlowStatus;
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
import org.jspecify.annotations.Nullable;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Flow extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long projectId;

    private String name;

    private @Nullable String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private FlowStatus status;

    public Flow(long projectId, String name, @Nullable String description) {
        super();
        this.projectId = projectId;
        this.name = name;
        this.description = description;
        status = FlowStatus.ACTIVE;
    }

    public boolean isArchived() {
        return status == FlowStatus.ARCHIVED;
    }

    public void moveTo(long newProjectId) {
        projectId = newProjectId;
    }

    public void rename(String newName) {
        name = newName;
    }

    public void describe(String newDescription) {
        description = newDescription;
    }

    public void changeStatus(FlowStatus newStatus) {
        status = newStatus;
    }
}
