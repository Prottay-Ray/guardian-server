package io.github.prottayray.guardian.server.util;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.Schema;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/*
 * Follows references between the schemas of an OpenAPI document.
 * Swagger's API exposes nested schemas as raw types, hence the suppression.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class OpenApiSchemas {

    private OpenApiSchemas() {}

    public static Set<String> reachableNames(List<Schema<?>> roots, Map<String, Schema> schemas) {
        Set<String> names = new LinkedHashSet<>();
        roots.forEach(root -> collectNames(root, schemas, names));
        return names;
    }

    private static void collectNames(Schema<?> root, Map<String, Schema> schemas, Set<String> names) {
        withNested(root)
                .map(OpenApiSchemas::referencedName)
                .filter(schemas::containsKey)
                .filter(names::add)
                .forEach(name -> collectNames(Lookup.require(schemas, name), schemas, names));
    }

    public static Stream<Schema<?>> withNested(Schema<?> schema) {
        Stream<Schema<?>> nested = Stream.of(
                        schema.getProperties() == null
                                ? null
                                : schema.getProperties().values(),
                        schema.getItems() == null ? null : List.of(schema.getItems()),
                        schema.getAnyOf(),
                        schema.getOneOf(),
                        schema.getAllOf())
                .filter(Objects::nonNull)
                .flatMap(schemas -> ((Collection<Schema<?>>) (Collection<?>) schemas).stream());
        return Stream.concat(Stream.of(schema), nested.flatMap(OpenApiSchemas::withNested));
    }

    public static String referencedName(Schema<?> schema) {
        String reference = schema.get$ref();
        return reference == null ? "" : reference.substring(Components.COMPONENTS_SCHEMAS_REF.length());
    }
}
