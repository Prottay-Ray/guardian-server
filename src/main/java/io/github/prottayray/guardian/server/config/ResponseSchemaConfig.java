package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.util.OpenApiSchemas;
import io.swagger.v3.core.util.AnnotationsUtils;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/*
 * Responses always contain every field, so all their fields are documented as required. Errors differ, and
 * ProblemSchemas describes them.
 * Requests may omit fields, so a schema used in both directions is copied for requests, for example
 * FlowGraph as FlowGraphInput. Which fields can be null comes from @Nullable.
 */
// Swagger's API exposes nested schemas as raw types.
@SuppressWarnings("rawtypes")
@Configuration(proxyBeanMethods = false)
public class ResponseSchemaConfig {

    private static final String REQUEST_SUFFIX = "Input";
    private static final String NULL_TYPE = "null";
    private static final String SUCCESS = "2";

    @Bean
    OpenApiCustomizer requiredResponseFields() {
        return document -> {
            Map<String, Schema> schemas = document.getComponents().getSchemas();
            schemas.values().stream()
                    .flatMap(OpenApiSchemas::withNested)
                    .filter(ResponseSchemaConfig::isNullableEnum)
                    .forEach(schema -> schema.addEnumItemObject(null));
            Set<String> responseNames = OpenApiSchemas.reachableNames(responseSchemas(document), schemas);
            separateRequests(requestSchemas(document), responseNames, schemas);
            responseNames.stream()
                    .map(schemas::get)
                    .filter(schema -> schema.getProperties() != null)
                    .forEach(ResponseSchemaConfig::requireAllFields);
        };
    }

    // A nullable enum must also list null, otherwise strict validators reject it.
    private static boolean isNullableEnum(Schema<?> schema) {
        return schema.getEnum() != null
                && schema.getTypes() != null
                && schema.getTypes().contains(NULL_TYPE);
    }

    private static void requireAllFields(Schema<?> schema) {
        schema.setRequired(List.copyOf(schema.getProperties().keySet()));
    }

    private static void separateRequests(
            List<Schema<?>> requestBodies, Set<String> responseNames, Map<String, Schema> schemas) {
        Set<String> requestNames = OpenApiSchemas.reachableNames(requestBodies, schemas);
        Map<String, Schema> copies = new HashMap<>();
        requestNames.stream()
                .filter(responseNames::contains)
                .forEach(name -> copies.put(name, AnnotationsUtils.clone(schemas.get(name), true)));

        List<Schema<?>> requestSchemas = new ArrayList<>(requestBodies);
        requestNames.forEach(name -> requestSchemas.add(copies.getOrDefault(name, schemas.get(name))));
        requestSchemas.stream()
                .flatMap(OpenApiSchemas::withNested)
                .filter(schema -> copies.containsKey(OpenApiSchemas.referencedName(schema)))
                .forEach(schema -> schema.set$ref(schema.get$ref() + REQUEST_SUFFIX));
        copies.forEach((name, copy) -> schemas.put(name + REQUEST_SUFFIX, copy));
    }

    private static List<Schema<?>> requestSchemas(OpenAPI document) {
        return operations(document)
                .map(Operation::getRequestBody)
                .filter(Objects::nonNull)
                .flatMap(body -> schemasOf(body.getContent()))
                .toList();
    }

    private static List<Schema<?>> responseSchemas(OpenAPI document) {
        return operations(document)
                .flatMap(operation -> operation.getResponses().entrySet().stream())
                .filter(response -> response.getKey().startsWith(SUCCESS))
                .flatMap(response -> schemasOf(response.getValue().getContent()))
                .toList();
    }

    private static Stream<Operation> operations(OpenAPI document) {
        return document.getPaths().values().stream()
                .map(PathItem::readOperations)
                .flatMap(Collection::stream);
    }

    private static Stream<Schema<?>> schemasOf(Map<String, MediaType> content) {
        return content == null
                ? Stream.empty()
                : content.values().stream().<Schema<?>>map(MediaType::getSchema).filter(Objects::nonNull);
    }
}
