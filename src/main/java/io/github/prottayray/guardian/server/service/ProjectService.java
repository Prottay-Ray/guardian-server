package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.AdvisoryLocks;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.ProjectStatistics;
import io.github.prottayray.guardian.server.repository.AdvisoryLockRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.requestdto.CreateProjectRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateProjectRequest;
import io.github.prottayray.guardian.server.responsedto.ProjectListResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final FlowRepository flows;
    private final ProjectLockService projectLocks;
    private final AdvisoryLockRepository advisoryLocks;
    private final AccessService access;
    private final AccessLevelService accessLevels;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ProjectListResponse list(Caller caller) {
        List<Project> rows = projects.findVisible(caller.userId(), caller.admin()).stream()
                .filter(project -> caller.coversProject(project.getId()))
                .toList();
        log.debug("Listed {} projects", rows.size());
        return new ProjectListResponse(toResponses(rows, caller));
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(long id, Caller caller) {
        return toResponse(access.requireProject(id, AccessLevel.VIEWER, caller), caller);
    }

    public ProjectResponse create(CreateProjectRequest request, Caller caller) {
        access.requireProjectCreation(caller);
        requireNameAvailable(request.name());
        Project project = projects.saveAndFlush(new Project(request.name(), request.description()));
        members.saveAndFlush(new ProjectMember(project.getId(), caller.userId(), AccessLevel.MANAGER));
        audit.recordChange(AuditAction.PROJECT_CREATED, project.getId(), Map.of(), AuditMapper.describe(project));
        audit.record(AuditEntry.of(AuditAction.PROJECT_MEMBER_SET, project.getId())
                .affecting(caller.userId())
                .changing("accessLevel", null, AccessLevel.MANAGER));
        log.info("User {} created project {}", caller.userId(), project.getId());
        return toResponse(project, caller);
    }

    public ProjectResponse update(long id, UpdateProjectRequest request, Caller caller) {
        Project project = projectLocks.lockForChange(id, caller);
        if (request.name() != null && !request.name().equalsIgnoreCase(project.getName())) {
            requireNameAvailable(request.name());
        }
        Map<String, String> before = AuditMapper.describe(project);
        Optional.ofNullable(request.name()).ifPresent(project::rename);
        Optional.ofNullable(request.description()).ifPresent(project::describe);
        audit.recordChange(AuditAction.PROJECT_UPDATED, id, before, AuditMapper.describe(project));
        log.info("User {} updated project {}", caller.userId(), id);
        return toResponse(projects.saveAndFlush(project), caller);
    }

    public void delete(long id, Caller caller) {
        advisoryLocks.lockUntilCommit(AdvisoryLocks.PROJECT_DELETION);
        Project project = projectLocks.lockForChange(id, caller);
        if (flows.existsByProjectId(id)) {
            throw new ApiException(ErrorCode.PROJECT_IN_USE, "Move or delete the flows of the project first");
        }
        if (projects.count() == 1) {
            throw new ApiException(ErrorCode.LAST_PROJECT, "The last project cannot be deleted");
        }
        projects.delete(project);
        audit.recordChange(AuditAction.PROJECT_DELETED, id, AuditMapper.describe(project), Map.of());
        log.info("User {} deleted project {}", caller.userId(), id);
    }

    private ProjectResponse toResponse(Project project, Caller caller) {
        return toResponses(List.of(project), caller).get(0);
    }

    private List<ProjectResponse> toResponses(List<Project> rows, Caller caller) {
        List<Long> ids = rows.stream().map(Project::getId).toList();
        Map<Long, AccessLevel> levels = accessLevels.onProjects(ids, caller);
        Map<Long, ProjectStatistics> statistics = projects.findStatistics(ids).stream()
                .collect(Collectors.toMap(ProjectStatistics::projectId, Function.identity()));
        return rows.stream()
                .map(project ->
                        ProjectMapper.toResponse(project, levels.get(project.getId()), statistics.get(project.getId())))
                .toList();
    }

    private void requireNameAvailable(String name) {
        if (projects.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "The project name is already in use");
        }
    }
}
