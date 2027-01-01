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
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public final class ConfigurationMapper {

    private ConfigurationMapper() {}

    public static SdkEnvironmentResponse toResponse(Environment environment) {
        return new SdkEnvironmentResponse(environment.getId(), environment.getName(), environment.getType());
    }

    public static FlowVersionConfigurationResponse toResponse(
            FlowVersion version,
            List<Stage> stages,
            List<StageConnector> connectors,
            Map<Long, String> serviceNames,
            long callingServiceId) {
        Map<Long, UUID> stageKeys = stages.stream().collect(Collectors.toMap(Stage::getId, Stage::getStageKey));
        return new FlowVersionConfigurationResponse(
                version.getRandomId(),
                version.getVersion(),
                // Every SDK knows the rules of 1.0. A later rule adds its name here for the versions that use it.
                List.of(),
                version.isContextPropagationEnabled(),
                version.isSharesRequests(),
                stages.stream()
                        .map(stage -> toResponse(
                                stage,
                                Lookup.require(serviceNames, stage.getServiceId()),
                                stage.getServiceId() == callingServiceId))
                        .toList(),
                connectors.stream()
                        .map(connector -> new ConnectorConfigurationResponse(
                                Lookup.require(stageKeys, connector.getFromStageId()),
                                Lookup.require(stageKeys, connector.getToStageId())))
                        .toList());
    }

    public static FlowConfigurationResponse toResponse(DeliveredFlow flow) {
        return new FlowConfigurationResponse(
                flow.id(),
                flow.projectId(),
                flow.name(),
                flow.enabled(),
                flow.enforcementMode(),
                flow.publishedVersionId(),
                flow.nextVersionId(),
                flow.previousVersionId(),
                flow.versionIds());
    }

    private static StageConfigurationResponse toResponse(Stage stage, String serviceName, boolean isOwn) {
        StageNode node = StageMapper.toNode(stage);
        return new StageConfigurationResponse(
                node.stageKey(),
                serviceName,
                node.requiredName(),
                node.storagePolicy(),
                node.ttlMs(),
                node.contextKeys(),
                isOwn ? node.requiredIdentifier() : node.requiredIdentifier().withoutRequests(),
                isOwn ? node.validatorOrDefault() : node.validatorOrDefault().withoutExpressions());
    }
}
