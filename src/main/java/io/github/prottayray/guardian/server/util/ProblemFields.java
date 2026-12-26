package io.github.prottayray.guardian.server.util;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.DateTimeSchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.media.UUIDSchema;
import java.util.Arrays;

// The additional fields of some error responses.
final class ProblemFields {
    static final String FLOWS = "flows";
    static final String FLOW_COUNT = "flowCount";
    static final String VERSIONS = "versions";
    static final String VERSION_COUNT = "versionCount";
    static final String ERRORS = "errors";
    static final String STAGE_KEY = "stageKey";

    private ProblemFields() {}

    static Schema<?> schemaOf(ErrorCode code, String field) {
        return switch (field) {
            case "requiredLevel" -> accessLevel();
            case "audienceIds" ->
                listOf(new StringSchema()).description("The audiences that another setting already covers");
            case "services" ->
                listOf(new StringSchema()).description("Names of the services that the project does not have");
            case STAGE_KEY ->
                new UUIDSchema().description("The stage whose expression was evaluated when the limit was reached");
            case FLOWS -> listOf(record("name").addProperty("id", id())).description("Some of the flows");
            case VERSIONS -> listOf(deliveredVersion()).description("Some of the versions that runs still use");
            case FLOW_COUNT, VERSION_COUNT -> id().description("How many there are in total");
            default -> problemsOf(code);
        };
    }

    private static Schema<?> problemsOf(ErrorCode code) {
        return code == ErrorCode.INVALID_REQUEST
                ? listOf(record("field", "message")).description("The fields that are not valid")
                : listOf(reference("ValidationIssue"));
    }

    private static Schema<?> accessLevel() {
        StringSchema schema = new StringSchema();
        Arrays.stream(AccessLevel.values()).map(Enum::name).forEach(schema::addEnumItem);
        return schema.description("The level that is needed. Left out when no level is enough");
    }

    private static Schema<?> deliveredVersion() {
        return record("flowName", "environmentName")
                .addProperty("flowId", id())
                .addProperty("version", new IntegerSchema())
                .addProperty("environmentId", id())
                .addProperty(
                        "deliveredUntil",
                        new DateTimeSchema().description("Nothing needs the version after this time"));
    }

    private static Schema<?> id() {
        return new IntegerSchema().format("int64");
    }

    private static Schema<?> record(String... textFields) {
        Schema<?> schema = new ObjectSchema();
        Arrays.stream(textFields).forEach(field -> schema.addProperty(field, new StringSchema()));
        return schema;
    }

    private static Schema<?> listOf(Schema<?> items) {
        return new ArraySchema().items(items);
    }

    static Schema<?> reference(String name) {
        return new Schema<>().$ref(Components.COMPONENTS_SCHEMAS_REF + name);
    }
}
