package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.ConnectServiceRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.FindFlowsRequest;
import io.github.prottayray.guardian.server.requestdto.FlowSearchRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.FoundFlowsResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceConnectionsResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceSetupResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Shows coding agents what there is, with the services of the console, so that the same rules apply.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AgentOverviewService {

    // An agent has to read everything that it receives.
    private static final int FLOWS = 20;

    private final ProjectService projects;
    private final ProjectAssignmentService assignments;
    private final EnvironmentService environments;
    private final FlowSearchService search;
    private final SdkInstanceService instances;

    public FoundFlowsResponse find(FindFlowsRequest request, Caller caller) {
        FlowSearchRequest filter = new FlowSearchRequest(
                request.name(), null, null, null, null, null, request.projectId(), null, null, null);
        CursorPageResponse<FlowResponse> page =
                search.search(filter, new CursorPageRequest(request.cursor(), FLOWS), caller);
        log.debug("Found {} flows for an agent", page.items().size());
        return new FoundFlowsResponse(
                projects.list(caller).items(), environments.list().items(), page.items(), page.nextCursor());
    }

    public ServiceSetupResponse setup(ConnectServiceRequest request, String guide, Caller caller) {
        List<ProjectServiceResponse> assigned =
                assignments.list(request.projectId(), caller).items();
        ServiceConnectionsResponse connections = null;
        if (request.serviceId() != null) {
            if (assigned.stream().noneMatch(service -> service.serviceId() == request.serviceId())) {
                throw new ResourceNotFoundException("Service of this project");
            }
            connections = instances.summarize(request.serviceId(), caller);
        }
        List<EnvironmentResponse> all = environments.list().items();
        return new ServiceSetupResponse(assigned, connections, all, guide);
    }
}
