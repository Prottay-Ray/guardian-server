package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.FlowMemberRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Decides who may do what in projects and flows.
 * Someone without any access gets the same answer as for something that does not exist.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessService {

    private static final String PROJECT_RESOURCE = "Project";
    private static final String FLOW_RESOURCE = "Flow";

    private final ProjectRepository projects;
    private final ProjectMemberRepository projectMembers;
    private final FlowRepository flows;
    private final FlowMemberRepository flowMembers;
    private final AccessLevelService levels;

    public Flow requireFlow(long flowId, AccessLevel needed, Caller caller) {
        Flow flow = flows.findById(flowId).orElseThrow(() -> new ResourceNotFoundException(FLOW_RESOURCE));
        requireLevel(flow, needed, caller);
        return flow;
    }

    public void requireLevel(Flow flow, AccessLevel needed, Caller caller) {
        AccessLevel actual = levels.onFlows(List.of(flow), caller).get(flow.getId());
        requireLevel(FLOW_RESOURCE, actual, needed, caller);
    }

    public Project requireProject(long projectId, AccessLevel needed, Caller caller) {
        Project project =
                projects.findById(projectId).orElseThrow(() -> new ResourceNotFoundException(PROJECT_RESOURCE));
        requireLevel(project, needed, caller);
        return project;
    }

    public void requireLevel(Project project, AccessLevel needed, Caller caller) {
        AccessLevel actual = levels.onProjects(List.of(project.getId()), caller).get(project.getId());
        requireLevel(PROJECT_RESOURCE, actual, needed, caller);
    }

    // Access to a flow reveals its project, so a missing level is no secret here.
    public void requireProjectOf(Flow flow, AccessLevel needed, Caller caller) {
        long projectId = flow.getProjectId();
        AccessLevel actual = levels.onProjects(List.of(projectId), caller).get(projectId);
        if (actual == null || !actual.includes(needed)) {
            throw denied(needed, caller);
        }
    }

    // Someone who only has access to a flow needs to know which services its project may use.
    public void requireServicesOfProject(long projectId, Caller caller) {
        if (!caller.covers(projectId) || !flowMembers.existsInProject(caller.userId(), projectId)) {
            requireProject(projectId, AccessLevel.VIEWER, caller);
        }
    }

    public void requireProjectCreation(Caller caller) {
        caller.requirePerson();
        if (!caller.admin() && !projectMembers.existsByUserIdAndAccessLevel(caller.userId(), AccessLevel.MANAGER)) {
            throw denied(AccessLevel.MANAGER, caller);
        }
    }

    // A flow can block requests of its services, so this decides who can do that.
    public void requireServiceAssignment(Caller caller) {
        caller.requirePerson();
        if (!caller.admin()) {
            log.debug("User {} is no administrator and cannot assign services", caller.userId());
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Only an administrator decides which services a project may use. Ask one to change it");
        }
    }

    private static void requireLevel(String resource, @Nullable AccessLevel actual, AccessLevel needed, Caller caller) {
        if (actual == null) {
            log.debug("User {} has no access to the requested {}", caller.userId(), resource);
            throw new ResourceNotFoundException(resource);
        }
        if (!actual.includes(needed)) {
            throw denied(needed, caller);
        }
    }

    private static ApiException denied(AccessLevel needed, Caller caller) {
        log.debug("User {} lacks the access level {}", caller.userId(), needed);
        return new ApiException(
                ErrorCode.ACCESS_DENIED, "A higher access level is required", Map.of("requiredLevel", needed));
    }
}
