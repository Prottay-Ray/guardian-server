package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.mapper.PublicationWarningMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.OtherFlow;
import io.github.prottayray.guardian.server.model.PlannedPublication;
import io.github.prottayray.guardian.server.model.RequestKey;
import io.github.prottayray.guardian.server.responsedto.OtherFlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Warns when another flow already checks a request. Whoever may not see the service only learns that there is one.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OtherFlowWarningService {

    private static final Comparator<OtherFlowResponse> STRICTER_FIRST = Comparator.comparing(
                    OtherFlowResponse::enforcementMode, Comparator.reverseOrder())
            .thenComparing(OtherFlowResponse::name)
            .thenComparing(OtherFlowResponse::id);

    private final RequestUseService requestUses;
    private final OtherFlowService otherFlows;
    private final ServiceAccessService serviceAccess;

    // The names belong to the IDs of the services of the flow.
    public List<PublicationWarningResponse> find(
            PlannedPublication planned, Map<Long, String> serviceNames, Caller caller) {
        Map<RequestKey, Map<Long, EnforcementMode>> uses = requestUses.findInOtherFlows(planned);
        if (uses.isEmpty()) {
            return List.of();
        }
        Set<Long> visibleServices = serviceAccess.findVisible(serviceNames.keySet(), caller);
        Map<Long, OtherFlow> described = otherFlows.describe(
                uses.values().stream().flatMap(modes -> modes.keySet().stream()).collect(Collectors.toSet()), caller);
        log.debug("Warning user {} about {} requests", caller.userId(), uses.size());
        return planned.stagesWithRequest().stream()
                .filter(stage -> uses.containsKey(RequestKey.of(stage)))
                .flatMap(stage -> {
                    String serviceName = serviceNames.get(stage.serviceId());
                    return visibleServices.contains(stage.serviceId())
                            ? toResponses(uses.get(RequestKey.of(stage)), described)
                                    .map(other -> PublicationWarningMapper.aboutRequest(stage, serviceName, other))
                            : Stream.of(PublicationWarningMapper.aboutRequest(stage, serviceName, null));
                })
                .toList();
    }

    private static Stream<OtherFlowResponse> toResponses(
            Map<Long, EnforcementMode> modes, Map<Long, OtherFlow> described) {
        return modes.entrySet().stream()
                .map(entry -> PublicationWarningMapper.toResponse(described.get(entry.getKey()), entry.getValue()))
                .sorted(STRICTER_FIRST);
    }
}
