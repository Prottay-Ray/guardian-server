package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageIdentifier;
import io.github.prottayray.guardian.server.entity.StageValidator;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;

public final class StageMapper {

    private StageMapper() {}

    public static Stage toEntity(StageNode node, long flowVersionId) {
        Stage stage = Stage.builder()
                .stageKey(node.stageKey())
                .flowVersionId(flowVersionId)
                .serviceId(node.serviceId())
                .name(node.name())
                .type(node.type())
                .contextStoragePolicy(node.contextStoragePolicy())
                .ttlMs(node.ttlMs())
                .contextWhitelist(node.contextWhitelist())
                .positionX(node.positionX())
                .positionY(node.positionY())
                .build();
        if (node.identifier() != null) {
            stage.attach(toEntity(node.identifier(), stage));
        }
        if (node.validator() != null) {
            stage.attach(toEntity(node.validator(), stage));
        }
        return stage;
    }

    public static StageNode toNode(Stage stage) {
        return new StageNode(
                stage.getStageKey(),
                stage.getServiceId(),
                stage.getName(),
                stage.getType(),
                stage.getContextStoragePolicy(),
                stage.getTtlMs(),
                stage.getContextWhitelist(),
                stage.getPositionX(),
                stage.getPositionY(),
                toSpec(stage.getIdentifier()),
                toSpec(stage.getValidator()));
    }

    private static StageIdentifier toEntity(IdentifierSpec identifier, Stage stage) {
        return StageIdentifier.builder()
                .stage(stage)
                .requestMatcher(identifier.requestMatcher())
                .resolutionPolicy(identifier.resolutionPolicy())
                .lookupParams(identifier.lookupParams())
                .indexParams(identifier.indexParams())
                .build();
    }

    private static StageValidator toEntity(ValidatorSpec validator, Stage stage) {
        return StageValidator.builder()
                .stage(stage)
                .delayMinMs(validator.delayMinMs())
                .delayMaxMs(validator.delayMaxMs())
                .repeatMin(validator.repeatMin())
                .repeatMax(validator.repeatMax())
                .requestValidator(validator.requestValidator())
                .responseValidator(validator.responseValidator())
                .build();
    }

    private static IdentifierSpec toSpec(StageIdentifier identifier) {
        if (identifier == null) {
            return null;
        }
        return new IdentifierSpec(
                identifier.getRequestMatcher(),
                identifier.getResolutionPolicy(),
                identifier.getLookupParams(),
                identifier.getIndexParams());
    }

    private static ValidatorSpec toSpec(StageValidator validator) {
        if (validator == null) {
            return null;
        }
        return new ValidatorSpec(
                validator.getDelayMinMs(),
                validator.getDelayMaxMs(),
                validator.getRepeatMin(),
                validator.getRepeatMax(),
                validator.getRequestValidator(),
                validator.getResponseValidator());
    }
}
