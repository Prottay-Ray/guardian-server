package io.github.prottayray.guardian.server.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.prottayray.guardian.server.service.AgentAuditService;
import io.github.prottayray.guardian.server.service.AgentDraftService;
import io.github.prottayray.guardian.server.service.AgentExplanationService;
import io.github.prottayray.guardian.server.service.AgentOverviewService;
import io.github.prottayray.guardian.server.service.AgentPublicationService;
import jakarta.validation.constraints.Size;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

// Agents only know the schemas, so these have to name exactly the fields that the server reads.
class ToolDefinitionTest {

    private static final AgentTools TOOLS = new AgentTools(
            mock(AgentOverviewService.class),
            mock(AgentExplanationService.class),
            mock(AgentDraftService.class),
            mock(AgentPublicationService.class),
            mock(AgentAuditService.class),
            JsonMapper.builder().build());

    @Test
    void whenSchemaDescribesArguments_thenItHasTheFieldsOfTheRequest() {
        for (AgentTool<?> tool : TOOLS.all()) {
            compare(tool.name(), tool.definition().inputSchema(), tool.argumentsType());
        }
    }

    // Otherwise an agent writes something that is refused, or keeps to a limit that does not exist.
    private static void compareLimit(String name, Map<?, ?> property, RecordComponent field) {
        Object described = property.get(field.getType() == String.class ? "maxLength" : "maxItems");
        Size size = field.getAccessor().getAnnotation(Size.class);
        assertThat(described).as(name).isEqualTo(size == null ? null : size.max());
    }

    private static void compareValues(String path, Map<?, ?> schema, Class<?> type) {
        assertThat((List<?>) schema.get("enum"))
                .as(path)
                .filteredOn(Objects::nonNull)
                .extracting(String::valueOf)
                .containsExactlyInAnyOrderElementsOf(Arrays.stream(type.getEnumConstants())
                        .map(String::valueOf)
                        .toList());
    }

    private static void compare(String path, Map<?, ?> schema, Class<?> type) {
        if (type.isEnum()) {
            compareValues(path, schema, type);
        }
        if (!type.isRecord()) {
            return;
        }
        Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
        List<String> fields = Arrays.stream(type.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();
        assertThat(properties.keySet())
                .as(path)
                .extracting(String::valueOf)
                .containsExactlyInAnyOrderElementsOf(fields);
        assertThat(schema.get("additionalProperties")).as(path).isEqualTo(false);
        for (RecordComponent field : type.getRecordComponents()) {
            Map<?, ?> property = (Map<?, ?>) properties.get(field.getName());
            String name = path + "." + field.getName();
            compareLimit(name, property, field);
            if (field.getGenericType() instanceof ParameterizedType list) {
                compare(name, (Map<?, ?>) property.get("items"), (Class<?>) list.getActualTypeArguments()[0]);
            } else {
                compare(name, property, field.getType());
            }
        }
    }
}
