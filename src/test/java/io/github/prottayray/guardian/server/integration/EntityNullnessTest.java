package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.IntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.metamodel.mapping.EmbeddableValuedModelPart;
import org.hibernate.metamodel.mapping.internal.BasicAttributeMapping;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// The checker of the build cannot see that JPA fills the fields of an entity. So the database says which can be null.
class EntityNullnessTest extends IntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void whenColumnCanBeNull_thenFieldSaysSo() {
        Set<String> nullable = new TreeSet<>(jdbc.sql("""
                        select table_name || '.' || column_name from information_schema.columns
                        where table_schema = current_schema() and is_nullable = 'YES'
                        """).query(String.class).list());
        List<String> wrong = new ArrayList<>();
        List<String> compared = new ArrayList<>();
        entityManagerFactory
                .unwrap(SessionFactoryImplementor.class)
                .getMappingMetamodel()
                .forEachEntityDescriptor(entity -> entity.getAttributeMappings().forEach(attribute -> {
                    compared.add(attribute.getAttributeName());
                    compare(entity.getMappedClass(), attribute, false, nullable, wrong);
                }));

        assertThat(compared).hasSizeGreaterThan(50);
        assertThat(wrong).isEmpty();
    }

    // A part of something that can be missing is only there together with it.
    private static void compare(
            Class<?> owner, AttributeMapping attribute, boolean inOptional, Set<String> nullable, List<String> wrong) {
        Field field = findField(owner, attribute.getAttributeName());
        if (field == null) {
            // Hibernate adds the key of an entity with several IDs, which are fields of their own.
            return;
        }
        boolean saysNullable = field.getAnnotatedType().isAnnotationPresent(Nullable.class);
        if (attribute instanceof EmbeddableValuedModelPart part) {
            part.getEmbeddableTypeDescriptor()
                    .getAttributeMappings()
                    .forEach(inner -> compare(field.getType(), inner, inOptional || saysNullable, nullable, wrong));
        } else if (attribute instanceof BasicAttributeMapping column
                && !field.getType().isPrimitive()) {
            String name = column.getContainingTableExpression() + "." + column.getSelectionExpression();
            if (nullable.contains(name) != saysNullable && !(inOptional && !saysNullable)) {
                wrong.add(owner.getSimpleName() + "." + field.getName() + " and " + name);
            }
        }
    }

    private static @Nullable Field findField(Class<?> owner, String name) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    return field;
                }
            }
        }
        return null;
    }
}
