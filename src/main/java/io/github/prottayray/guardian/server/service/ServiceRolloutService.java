package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.mapper.InstanceProblemMapper;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.InstanceProblem;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.responsedto.ServiceRolloutResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Puts together how far a setting has reached one service, and what does not work there.
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceRolloutService {

    private final AffectedInstanceService affectedInstances;

    public ServiceRolloutResponse summarize(
            List<FlowSetting> current,
            FlowSetting setting,
            ManagedService service,
            FlowVersion version,
            FlowGraph graph) {
        ServiceEnvironment place = new ServiceEnvironment(service.getId(), setting.getEnvironmentId());
        List<SdkInstance> affected = affectedInstances.find(place, current, setting);
        List<InstanceState> reported = affectedInstances.findStates(place, affected);
        log.debug("Setting {} is for {} instances of service {}", setting.getId(), affected.size(), service.getId());
        return new ServiceRolloutResponse(
                setting.getId(),
                service.getId(),
                service.getName(),
                affected.size(),
                affectedInstances.countUpdated(setting, version, affected),
                reported.size(),
                InstanceProblemMapper.toResponses(InstanceProblem.find(
                        graph, version.getRandomId(), service.getId(), setting.getEnforcementMode(), reported)));
    }
}
