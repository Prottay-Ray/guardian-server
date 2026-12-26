package io.github.prottayray.guardian.server.trial;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.model.SeenRequest;
import io.github.prottayray.guardian.server.model.TrialRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

// The SDK tests against the same file.
class PathExamplesTest {

    private record Example(
            String target, @Nullable String path, @Nullable List<String> segments) {}

    private record Examples(String description, List<Example> paths) {}

    @ParameterizedTest
    @MethodSource("examples")
    void whenPathIsRead_thenExpressionsSeeWhatTheExampleSays(Example example) {
        SeenRequest request = RequestReader.read(new TrialRequest("GET", example.target(), List.of(), null));

        Map<?, ?> values = (Map<?, ?>) RequestReader.variableOf(request).get(CelVariables.REQUEST);

        assertThat(request.path()).isEqualTo(example.path());
        if (example.segments() == null) {
            assertThat(values.get("path")).isSameAs(ValueView.UNREADABLE);
            assertThat(values.get("segments")).isSameAs(ValueView.UNREADABLE);
        } else {
            assertThat(values.get("segments")).isEqualTo(example.segments());
        }
    }

    static Stream<Example> examples() throws IOException {
        try (InputStream file = PathExamplesTest.class.getResourceAsStream("/path-examples.json")) {
            return JsonMapper.builder().build().readValue(file, Examples.class).paths().stream();
        }
    }
}
