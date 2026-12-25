package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.entity.ProjectServiceAssignment;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.model.ProjectStatistics;
import io.github.prottayray.guardian.server.responsedto.ProjectResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectSummaryResponse;

public final class ProjectMapper {

    private ProjectMapper() {}

    public static ProjectResponse toResponse(Project project, AccessLevel accessLevel, ProjectStatistics statistics) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                accessLevel,
                statistics.flowCount(),
                statistics.serviceCount(),
                statistics.memberCount(),
                statistics.lastActivityAt(),
                project.getCreatedAt(),
                project.getModifiedAt());
    }

    public static ProjectSummaryResponse toSummary(Project project) {
        return new ProjectSummaryResponse(project.getId(), project.getName());
    }

    public static ProjectServiceResponse toResponse(
            ProjectServiceAssignment assignment, ManagedService service, ActorNames names) {
        return new ProjectServiceResponse(
                service.getId(),
                service.getName(),
                service.getDescription(),
                service.getStatus(),
                assignment.getCreatedBy(),
                names.of(assignment.getCreatedBy()),
                assignment.getCreatedAt());
    }
}
