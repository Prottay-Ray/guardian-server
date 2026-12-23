package io.github.prottayray.guardian.server.entity;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Flow extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private EntityStatus status;

    private Long publishedVersionId;
    private Long publishedBy;
    private Instant publishedAt;

    public Flow(String name, String description) {
        super();
        this.name = name;
        this.description = description;
        status = EntityStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == EntityStatus.ACTIVE;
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

    public FlowPublication publish(long versionId, long actorId, Instant now) {
        FlowPublication publication = new FlowPublication(id, versionId, publishedVersionId, actorId, now);
        publishedVersionId = versionId;
        publishedBy = actorId;
        publishedAt = now;
        return publication;
    }
}
