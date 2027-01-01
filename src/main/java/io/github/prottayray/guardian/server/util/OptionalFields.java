package io.github.prottayray.guardian.server.util;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/*
 * In Java, a field that a request can leave out is @Nullable. In the document, it is only not required: null would be a
 * second way to say the same, and would be in the types that the console generates. The ones that are kept have always
 * been documented with null.
 */
@SuppressWarnings({"rawtypes", "unchecked"}) // Swagger's API exposes nested schemas as raw types.
public final class OptionalFields {

    private static final Set<String> SCHEMAS_WITH_NULL = Set.of("InstanceStateRequest", "VersionStateRequest");
    private static final Set<String> OPERATIONS_WITH_NULL = Set.of("checkPublication");
    private static final String NULL = "null";

    private OptionalFields() {}

    public static void describe(OpenAPI document, Collection<String> requestNames) {
        Map<String, Schema> schemas = document.getComponents().getSchemas();
        requestNames.stream()
                .filter(name -> !SCHEMAS_WITH_NULL.contains(name))
                .map(name -> Lookup.require(schemas, name))
                .filter(schema -> schema.getProperties() != null)
                .forEach(OptionalFields::removeNull);
        document.getPaths().values().stream()
                .map(PathItem::readOperations)
                .flatMap(Collection::stream)
                .filter(operation -> !OPERATIONS_WITH_NULL.contains(operation.getOperationId()))
                .filter(operation -> operation.getParameters() != null)
                .flatMap(operation -> operation.getParameters().stream())
                .forEach(OptionalFields::removeNull);
    }

    private static void removeNull(Schema schema) {
        Map<String, Schema> fields = schema.getProperties();
        fields.replaceAll((name, field) -> withoutNull(field));
    }

    private static void removeNull(Parameter parameter) {
        parameter.setSchema(withoutNull(parameter.getSchema()));
    }

    private static Schema<?> withoutNull(Schema<?> schema) {
        if (schema.getOneOf() != null) {
            List<Schema> others = schema.getOneOf().stream()
                    .filter(option ->
                            option.getTypes() == null || !option.getTypes().contains(NULL))
                    .toList();
            return others.size() == 1 ? others.get(0) : schema;
        }
        if (schema.getTypes() != null) {
            schema.getTypes().remove(NULL);
        }
        if (schema.getEnum() != null) {
            schema.getEnum().removeIf(Objects::isNull);
        }
        return schema;
    }
}
