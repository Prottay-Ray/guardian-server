package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.model.DeliveredFlow;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.responsedto.ConnectorConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.FlowConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.FlowVersionConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.SdkEnvironmentResponse;
import io.github.prottayray.guardian.server.responsedto.StageConfigurationResponse;
import java.util.List;
import java.util.Map;

public final class ConfigurationMapper {

    private ConfigurationMapper() {}

    public static SdkEnvironmentResponse toResponse(Environment environment) {
        return new SdkEnvironmentResponse(environment.getId(), environment.getName(), environment.getType());
    }

    public static FlowVersionConfigurationResponse toResponse(
            FlowVersion version, List<Stage> stages, List<StageConnector> connectors, Map<Long, String> serviceNames) {
        return new FlowVersionConfigurationResponse(
                version.getId(),
                version.getFlowId(),
                version.getVersion(),
                version.isContextPropagationEnabled(),
                stages.stream()
                        .map(stage -> toResponse(stage, serviceNames.get(stage.getServiceId())))
                        .toList(),
                connectors.stream().map(ConfigurationMapper::toResponse).toList());
    }

    public static FlowConfigurationResponse toResponse(DeliveredFlow flow) {
        return new FlowConfigurationResponse(
                flow.id(),
                flow.name(),
                flow.enabled(),
                flow.enforcementMode(),
                flow.publishedVersionId(),
                flow.effectiveAt(),
                flow.previousVersionId(),
                flow.versionIds());
    }

    private static StageConfigurationResponse toResponse(Stage stage, String serviceName) {
        StageNode node = StageMapper.toNode(stage);
        return new StageConfigurationResponse(
                stage.getId(),
                node.stageKey(),
                node.serviceId(),
                serviceName,
                node.name(),
                node.type(),
                node.storagePolicy(),
                node.ttlMs(),
                node.contextWhitelist(),
                node.identifier(),
                node.validatorOrDefault());
    }

    private static ConnectorConfigurationResponse toResponse(StageConnector connector) {
        return new ConnectorConfigurationResponse(connector.getFromStageId(), connector.getToStageId());
    }
}
