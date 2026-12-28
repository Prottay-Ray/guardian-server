package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.ProjectServiceAssignment;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.EditorSessionMapper;
import io.github.prottayray.guardian.server.mapper.FlowFileMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.FlowFile;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.repository.EditorSessionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.ProjectServiceAssignmentRepository;
import io.github.prottayray.guardian.server.requestdto.ImportFlowRequest;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Turns a flow file into unsaved work. Nothing is stored in the database, so the person sees the flow in the editor
 * and saves it there, with the same checks and entries in the audit log as for every other flow.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowImportService {

    private final FlowFileReader reader;
    private final EditorSessionFactory sessionFactory;
    private final EditorSessionRepository sessions;
    private final ProjectServiceAssignmentRepository assignments;
    private final ManagedServiceRepository services;

    public EditorSessionResponse open(ImportFlowRequest request, Caller caller) {
        caller.requirePerson();
        requireOneTarget(request);
        FlowFile file = reader.read(request.file());
        String name = request.name() == null ? file.name() : request.name();
        EditorSession opened = sessionFactory.create(
                new OpenSessionRequest(
                        request.flowId(),
                        null,
                        request.projectId(),
                        request.flowId() == null ? name : null,
                        request.description()),
                caller);
        Map<String, Long> serviceIds =
                findServices(file, request.services(), opened.flow().projectId());
        FlowGraph graph = FlowFileMapper.toGraph(file, serviceIds, opened.graph());
        // Like after a change of the person, so that the console asks before the work is lost.
        EditorSession session = opened.withGraph(graph, opened.expiresAt());
        sessions.create(session);
        log.info(
                "User {} imported a file into editing session {} for flow {}",
                caller.userId(),
                session.id(),
                request.flowId());
        return EditorSessionMapper.toResponse(session, false);
    }

    private static void requireOneTarget(ImportFlowRequest request) {
        boolean describesNewFlow =
                request.projectId() != null || request.name() != null || request.description() != null;
        if (request.flowId() != null && describesNewFlow) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST, "An existing flow keeps its project, name and description");
        }
        if (request.flowId() == null && request.projectId() == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "Send the project of the new flow, or an existing flow");
        }
    }

    private Map<String, Long> findServices(FlowFile file, Map<String, Long> chosen, long projectId) {
        Set<String> names =
                file.stages().stream().map(FlowFile.FileStage::service).collect(Collectors.toCollection(TreeSet::new));
        requireKnownNames(chosen, names);
        List<Long> assigned = assignments.findByProjectId(projectId).stream()
                .map(ProjectServiceAssignment::getServiceId)
                .toList();
        Map<String, Long> found = services.findAllById(assigned).stream()
                .collect(Collectors.toMap(ManagedService::getName, ManagedService::getId));
        Map<String, Long> result = new HashMap<>();
        names.forEach(name -> result.put(name, chosen.getOrDefault(name, found.get(name))));
        /*
         * The same answer for a service that does not exist and for one of another project, so that nobody can find out
         * which services there are.
         */
        List<String> missing = names.stream()
                .filter(name -> !assigned.contains(result.get(name)))
                .toList();
        if (!missing.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_NOT_IN_PROJECT,
                    "The project has no services with these names. Choose one of its services for each, or ask an "
                            + "administrator to assign them",
                    Map.of("services", missing));
        }
        return result;
    }

    private static void requireKnownNames(Map<String, Long> chosen, Set<String> names) {
        List<Map<String, String>> unknown = chosen.keySet().stream()
                .filter(name -> !names.contains(name))
                .sorted()
                .map(name -> Map.of("field", "services." + name, "message", "is not a service of the file"))
                .toList();
        if (!unknown.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "The request is invalid", Map.of("errors", unknown));
        }
    }
}
