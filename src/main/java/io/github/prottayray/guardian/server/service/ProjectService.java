package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.AdvisoryLocks;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.SessionIdentity;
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

    @Transactional(readOnly = true)
    public ProjectListResponse list(SessionIdentity caller) {
        List<Project> rows = projects.findVisible(caller.userId(), caller.admin());
        Map<Long, AccessLevel> levels =
                accessLevels.onProjects(rows.stream().map(Project::getId).toList(), caller);
        log.debug("Listed {} projects", rows.size());
        return new ProjectListResponse(rows.stream()
                .map(project -> ProjectMapper.toResponse(project, levels.get(project.getId())))
                .toList());
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(long id, SessionIdentity caller) {
        return toResponse(access.requireProject(id, AccessLevel.VIEWER, caller), caller);
    }

    public ProjectResponse create(CreateProjectRequest request, SessionIdentity caller) {
        access.requireProjectCreation(caller);
        requireNameAvailable(request.name());
        Project project = projects.saveAndFlush(new Project(request.name(), request.description()));
        members.saveAndFlush(new ProjectMember(project.getId(), caller.userId(), AccessLevel.MANAGER));
        log.info("User {} created project {}", caller.userId(), project.getId());
        return toResponse(project, caller);
    }

    public ProjectResponse update(long id, UpdateProjectRequest request, SessionIdentity caller) {
        Project project = projectLocks.lockForChange(id, caller);
        if (request.name() != null && !request.name().equalsIgnoreCase(project.getName())) {
            requireNameAvailable(request.name());
        }
        Optional.ofNullable(request.name()).ifPresent(project::rename);
        Optional.ofNullable(request.description()).ifPresent(project::describe);
        log.info("User {} updated project {}", caller.userId(), id);
        return toResponse(projects.saveAndFlush(project), caller);
    }

    public void delete(long id, SessionIdentity caller) {
        advisoryLocks.lockUntilCommit(AdvisoryLocks.PROJECT_DELETION);
        Project project = projectLocks.lockForChange(id, caller);
        if (flows.existsByProjectId(id)) {
            throw new ApiException(ErrorCode.PROJECT_IN_USE, "Move or delete the flows of the project first");
        }
        if (projects.count() == 1) {
            throw new ApiException(ErrorCode.LAST_PROJECT, "The last project cannot be deleted");
        }
        projects.delete(project);
        log.info("User {} deleted project {}", caller.userId(), id);
    }

    private ProjectResponse toResponse(Project project, SessionIdentity caller) {
        long id = project.getId();
        return ProjectMapper.toResponse(
                project, accessLevels.onProjects(List.of(id), caller).get(id));
    }

    private void requireNameAvailable(String name) {
        if (projects.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "The project name is already in use");
        }
    }
}
