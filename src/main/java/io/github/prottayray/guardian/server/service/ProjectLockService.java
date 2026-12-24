package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/*
 * Removing a service from a project or deleting it holds an exclusive lock.
 * Publishing and moving a flow hold a shared one, so the services they checked stay assigned until they commit.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectLockService {

    private static final String RESOURCE = "Project";

    private final ProjectRepository projects;
    private final AccessService access;

    public Project lockForChange(long projectId, SessionIdentity caller) {
        Project project =
                projects.findByIdForUpdate(projectId).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
        access.requireLevel(project, AccessLevel.MANAGER, caller);
        log.debug("Locked project {}", projectId);
        return project;
    }

    public void lockAssignments(long projectId) {
        projects.findByIdForShare(projectId).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
        log.debug("Locked the services of project {}", projectId);
    }
}
