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
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// Allows the flows of a project to use a service.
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
    private Long createdBy;

    @CreatedDate
    private Instant createdAt;

    public ProjectServiceAssignment(long projectId, long serviceId) {
        this.projectId = projectId;
        this.serviceId = serviceId;
    }

    public record Key(Long projectId, Long serviceId) implements Serializable {}
}
