package io.github.prottayray.guardian.server.util;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/*
 * Describes the error responses in the OpenAPI document. A code with additional fields has its own schema, and all
 * others share one, so that a client can tell from the code which fields there are.
 */
public final class ProblemSchemas {

    private static final String SHARED_NAME = "Problem";
    private static final List<String> COMMON_FIELDS = List.of("title", "status", "detail", "code");
    private static final Map<ErrorCode, List<String>> ADDITIONAL_FIELDS = Map.of(
            ErrorCode.INVALID_REQUEST, List.of(ProblemFields.ERRORS),
            ErrorCode.ACCESS_DENIED, List.of("requiredLevel"),
            ErrorCode.SETTING_EXISTS, List.of("audienceIds"),
            ErrorCode.SERVICE_IN_USE, List.of(ProblemFields.FLOWS, ProblemFields.FLOW_COUNT),
            ErrorCode.SERVICE_STILL_DELIVERED, List.of(ProblemFields.VERSIONS, ProblemFields.VERSION_COUNT),
            ErrorCode.ENVIRONMENT_IN_USE, List.of(ProblemFields.FLOWS, ProblemFields.FLOW_COUNT),
            ErrorCode.SERVICE_NOT_IN_PROJECT, List.of("services"),
            ErrorCode.FLOW_INVALID, List.of(ProblemFields.ERRORS, "warnings"),
            ErrorCode.TOO_MUCH_WORK, List.of(ProblemFields.STAGE_KEY));
    // These codes also have cases without their additional fields.
    private static final Set<ErrorCode> WITH_OPTIONAL_FIELDS = Set.of(
            ErrorCode.INVALID_REQUEST, ErrorCode.ACCESS_DENIED, ErrorCode.SETTING_EXISTS, ErrorCode.ENVIRONMENT_IN_USE);

    private ProblemSchemas() {}

    public static Map<String, Schema<?>> all() {
        Map<String, Schema<?>> schemas = new LinkedHashMap<>();
        List<ErrorCode> shared = Arrays.stream(ErrorCode.values())
                .filter(code -> !ADDITIONAL_FIELDS.containsKey(code))
                .toList();
        schemas.put(SHARED_NAME, problem(shared));
        ADDITIONAL_FIELDS.forEach((code, fields) -> {
            Schema<?> schema = problem(List.of(code));
            fields.forEach(field -> schema.addProperty(field, ProblemFields.schemaOf(code, field)));
            if (!WITH_OPTIONAL_FIELDS.contains(code)) {
                List<String> required = new ArrayList<>(schema.getRequired());
                required.addAll(fields);
                schema.setRequired(required);
            }
            schemas.put(nameOf(code), schema);
        });
        return schemas;
    }

    // All codes have the same status.
    public static ApiResponse response(List<ErrorCode> codes) {
        List<Schema<?>> references = codes.stream()
                .map(ProblemSchemas::nameOf)
                .distinct()
                .<Schema<?>>map(ProblemFields::reference)
                .toList();
        Schema<Object> alternatives = new Schema<>();
        references.forEach(alternatives::addOneOfItem);
        String description = codes.get(0).getStatus().getReasonPhrase() + ": "
                + codes.stream().map(code -> "`" + code + "`").collect(Collectors.joining(", "));
        ApiResponse response = new ApiResponse();
        if (codes.contains(ErrorCode.SERVER_BUSY)) {
            response.addHeaderObject(
                    "Retry-After",
                    new Header()
                            .description("Seconds to wait after `SERVER_BUSY`")
                            .schema(new IntegerSchema()));
        }
        return response.description(description)
                .content(new Content()
                        .addMediaType(
                                "application/problem+json",
                                new MediaType().schema(references.size() == 1 ? references.get(0) : alternatives)));
    }

    private static Schema<?> problem(List<ErrorCode> codes) {
        StringSchema code = new StringSchema();
        codes.forEach(value -> code.addEnumItem(value.name()));
        Schema<?> schema = new ObjectSchema()
                .addProperty("type", new StringSchema().description("Always about:blank, so tell errors by the code"))
                .addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema().description("An explanation for people, which can change"))
                .addProperty("instance", new StringSchema().description("The path of the request"))
                .addProperty("code", code);
        schema.setRequired(COMMON_FIELDS);
        return schema;
    }

    // SETTING_EXISTS becomes SettingExistsProblem.
    private static String nameOf(ErrorCode code) {
        return ADDITIONAL_FIELDS.containsKey(code)
                ? Arrays.stream(code.name().split("_"))
                        .map(word -> word.charAt(0) + word.substring(1).toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining("", "", SHARED_NAME))
                : SHARED_NAME;
    }
}
