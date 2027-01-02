package io.github.prottayray.guardian.server.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.github.prottayray.guardian.server.GuardianServerApplication;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

// The text of a record ends up in logs and error messages, and by default it shows every field.
class HiddenSecretsTest {

    private static final Pattern SECRET = Pattern.compile("(?i).*(password|secret|privateKey|token|body)");
    private static final String VALUE = "only-for-the-owner";

    @Test
    void whenRecordHasSecret_thenItsTextHidesIt() {
        List<Class<?>> records = new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages(GuardianServerApplication.class.getPackageName())
                        .stream()
                        .<Class<?>>map(JavaClass::reflect)
                        .filter(Class::isRecord)
                        .filter(type ->
                                Arrays.stream(type.getRecordComponents()).anyMatch(HiddenSecretsTest::isSecret))
                        .toList();

        assertThat(records).hasSizeGreaterThan(10);
        assertThat(records).allSatisfy(type -> assertThat(textOf(type)).doesNotContain(VALUE));
    }

    private static boolean isSecret(RecordComponent component) {
        return component.getType() == String.class
                && SECRET.matcher(component.getName()).matches();
    }

    private static String textOf(Class<?> type) throws ReflectiveOperationException {
        RecordComponent[] components = type.getRecordComponents();
        Constructor<?> constructor = type.getDeclaredConstructor(
                Arrays.stream(components).map(RecordComponent::getType).toArray(Class[]::new));
        constructor.setAccessible(true);
        return constructor
                .newInstance(Arrays.stream(components)
                        .map(HiddenSecretsTest::valueFor)
                        .toArray())
                .toString();
    }

    private static Object valueFor(RecordComponent component) {
        if (isSecret(component)) {
            return VALUE;
        }
        Class<?> type = MethodType.methodType(component.getType()).unwrap().returnType();
        if (type.isPrimitive()) {
            return Array.get(Array.newInstance(type, 1), 0);
        }
        if (type.isEnum()) {
            return type.getEnumConstants()[0];
        }
        return Stream.<Object>of("", List.of(), Map.of(), Set.of())
                .filter(type::isInstance)
                .findFirst()
                .orElseGet(() -> Mockito.mock(type));
    }
}
