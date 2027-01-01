package io.github.prottayray.guardian.server.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.github.prottayray.guardian.server.model.FlowFile;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/*
 * The checker of the build believes what a record says about its fields. Whoever sends a request can leave out every
 * field, and can send null in every list, so here each of them has to be nullable, validated or have a default.
 */
class RequestNullnessTest {

    private final Set<Class<?>> checked = new HashSet<>();
    private final List<String> wrong = new ArrayList<>();

    @Test
    void whenValueIsMissingInRequest_thenTypeSaysSo() {
        Stream<Class<?>> requests = new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages(PublishRequest.class.getPackageName())
                        .stream()
                        .map(JavaClass::reflect);
        Stream.concat(requests, Stream.of(FlowFile.class))
                .filter(Class::isRecord)
                .forEach(this::check);

        assertThat(checked).hasSizeGreaterThan(50);
        assertThat(wrong).isEmpty();
    }

    private void check(Class<?> type) {
        if (!type.isRecord() || !checked.add(type)) {
            return;
        }
        for (RecordComponent component : type.getRecordComponents()) {
            String name = type.getSimpleName() + "." + component.getName();
            if (!component.getType().isPrimitive()
                    && !allowsOrRefusesNull(component.getAnnotatedType(), component.getAccessor())
                    && !hasDefault(component)) {
                wrong.add(name);
            }
            checkNested(name, component.getAnnotatedType());
        }
    }

    private void checkNested(String name, AnnotatedType type) {
        if (type instanceof AnnotatedParameterizedType several) {
            AnnotatedType[] arguments = several.getAnnotatedActualTypeArguments();
            // The last one holds the elements of a list and the values of a map. A key in JSON is never null.
            AnnotatedType element = arguments[arguments.length - 1];
            if (!allowsOrRefusesNull(element, element)) {
                wrong.add(name + "[]");
            }
            checkNested(name + "[]", element);
        } else if (type.getType() instanceof Class<?> nested) {
            check(nested);
        }
    }

    private static boolean allowsOrRefusesNull(AnnotatedType type, AnnotatedElement constrained) {
        return type.isAnnotationPresent(Nullable.class)
                || Stream.of(NotNull.class, NotBlank.class, NotEmpty.class)
                        .anyMatch(constraint ->
                                constrained.isAnnotationPresent(constraint) || type.isAnnotationPresent(constraint));
    }

    // Whether the record replaces null, when everything else is missing as well.
    private static boolean hasDefault(RecordComponent component) {
        try {
            Class<?>[] types = Arrays.stream(component.getDeclaringRecord().getRecordComponents())
                    .map(RecordComponent::getType)
                    .toArray(Class[]::new);
            if (Arrays.stream(types).anyMatch(Class::isPrimitive)) {
                return false;
            }
            Object empty =
                    component.getDeclaringRecord().getDeclaredConstructor(types).newInstance(new Object[types.length]);
            return component.getAccessor().invoke(empty) != null;
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }
}
