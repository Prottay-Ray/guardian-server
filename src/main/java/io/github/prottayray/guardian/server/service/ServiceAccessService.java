package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowSelection;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Decides who sees which services. Administrators see all of them, and everybody else those of the projects they belong
 * to. A service that somebody cannot see gets the same answer as one that does not exist.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceAccessService {
    private final ManagedServiceRepository services;
    private final ProjectMemberRepository projectMembers;
    private final AccessLevelService levels;

    // Empty when nothing limits the caller. Who only has access to a flow needs to know what its project may use.
    public Optional<Set<Long>> findProjects(Caller caller) {
        Optional<FlowSelection> selection = caller.selection();
        if (caller.admin() && selection.isEmpty()) {
            return Optional.empty();
        }
        Stream<Long> open = caller.admin()
                ? selection.get().projectIds().stream()
                : projectMembers.findProjectIds(caller.userId()).stream().filter(caller::coversProject);
        return Optional.of(Stream.concat(open, levels.findProjectsOfSingleFlows(caller).stream())
                .collect(Collectors.toSet()));
    }

    public void requireVisible(long serviceId, Caller caller) {
        Optional<Set<Long>> projectIds = findProjects(caller);
        if (!services.existsVisible(serviceId, projectIds.isEmpty(), projectIds.orElse(Set.of()))) {
            log.debug("User {} cannot see service {}", caller.userId(), serviceId);
            throw new ResourceNotFoundException("Service");
        }
    }

    public Set<Long> findVisible(Collection<Long> serviceIds, Caller caller) {
        Optional<Set<Long>> projectIds = findProjects(caller);
        Set<Long> visible = services.findVisibleIds(serviceIds, projectIds.isEmpty(), projectIds.orElse(Set.of()));
        log.debug("User {} sees {} of {} services", caller.userId(), visible.size(), serviceIds.size());
        return visible;
    }
}
