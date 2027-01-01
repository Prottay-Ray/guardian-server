package io.github.prottayray.guardian.server.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "project_service")
@IdClass(ProjectServiceAssignment.Key.class)
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProjectServiceAssignment {

    @Id
    private Long projectId;

    @Id
    private Long serviceId;

    @CreatedBy
    private @Nullable Long createdBy;

    @CreatedDate
    private Instant createdAt;

    public ProjectServiceAssignment(long projectId, long serviceId) {
        this.projectId = projectId;
        this.serviceId = serviceId;
    }

    public record Key(Long projectId, Long serviceId) implements Serializable {}
}
