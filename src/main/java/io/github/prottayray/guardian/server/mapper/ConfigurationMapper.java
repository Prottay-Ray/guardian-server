package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.model.DeliverableVersion;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.responsedto.ConnectorConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.FlowSummaryResponse;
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
            DeliverableVersion deliverable,
            FlowVersion version,
            List<Stage> stages,
            List<StageConnector> connectors,
            Map<Long, String> serviceNames) {
        return new FlowVersionConfigurationResponse(
                version.getId(),
                version.getVersion(),
                toSummary(deliverable),
                version.isContextPropagationEnabled(),
                stages.stream()
                        .map(stage -> toResponse(stage, serviceNames.get(stage.getServiceId())))
                        .toList(),
                connectors.stream().map(ConfigurationMapper::toResponse).toList());
    }

    private static FlowSummaryResponse toSummary(DeliverableVersion deliverable) {
        return new FlowSummaryResponse(
                deliverable.flowId(),
                deliverable.flowName(),
                deliverable.enabled(),
                deliverable.enforcementMode(),
                deliverable.publishedVersionId(),
                deliverable.effectiveAt(),
                deliverable.previousVersionId());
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
