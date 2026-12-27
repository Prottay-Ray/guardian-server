package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.ProjectManager;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Says whom somebody can ask about a flow that they cannot open.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProjectManagerService {

    private static final int NAMES = 3;

    private final ProjectMemberRepository members;

    // By the ID of the project. Some people have their email address as their name, which is nobody else's business.
    public Map<Long, List<String>> findNames(Collection<Long> projectIds) {
        Map<Long, List<String>> names = members.findActiveManagers(projectIds).stream()
                .filter(manager -> !manager.displayName().contains("@"))
                .collect(Collectors.groupingBy(
                        ProjectManager::projectId,
                        Collectors.mapping(
                                ProjectManager::displayName,
                                Collectors.collectingAndThen(
                                        Collectors.toList(),
                                        found -> found.stream().limit(NAMES).toList()))));
        log.debug("Found the Managers of {} of {} projects", names.size(), projectIds.size());
        return names;
    }
}
