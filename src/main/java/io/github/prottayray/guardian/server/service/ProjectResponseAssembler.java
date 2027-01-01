package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.ProjectStatistics;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.responsedto.ProjectResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectResponseAssembler {

    private final ProjectRepository projects;
    private final AccessLevelService accessLevels;

    public ProjectResponse toResponse(Project project, Caller caller) {
        return toResponses(List.of(project), caller).get(0);
    }

    public List<ProjectResponse> toResponses(List<Project> rows, Caller caller) {
        List<Long> ids = rows.stream().map(Project::getId).toList();
        Map<Long, AccessLevel> levels = accessLevels.onProjects(ids, caller);
        Map<Long, ProjectStatistics> statistics = projects.findStatistics(ids).stream()
                .collect(Collectors.toMap(ProjectStatistics::projectId, Function.identity()));
        log.debug("Loaded what belongs to {} projects", rows.size());
        return rows.stream()
                .map(project -> ProjectMapper.toResponse(
                        project, Lookup.require(levels, project.getId()), Lookup.require(statistics, project.getId())))
                .toList();
    }
}
