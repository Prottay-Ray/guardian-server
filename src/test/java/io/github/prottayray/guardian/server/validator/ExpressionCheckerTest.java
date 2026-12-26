package io.github.prottayray.guardian.server.validator;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.ExpressionKind;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ExpressionCheckerTest {

    private record Example(ExpressionKind kind, String expression) {}

    @ParameterizedTest
    @MethodSource("validExamples")
    void whenExampleIsValid_thenItIsAccepted(Example example) {
        assertThat(errorsOf(example)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("refusedExamples")
    void whenExampleIsRefused_thenThereIsAnError(Example example) {
        assertThat(errorsOf(example)).isNotEmpty();
    }

    @Test
    void whenPatternComesFromRequest_thenMessageSaysWhatToUse() {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, "request.path.matches(request.body.pattern)")))
                .singleElement()
                .asString()
                .contains("must be a text in the expression itself", "startsWith()");
    }

    @ParameterizedTest
    @CsvSource({
        "request.path.matches('('), missing closing )",
        "context.id == 1, This expression can read request",
        "response.statusCode == 200, This expression can read request",
        "request.metod == 'POST', Use one of request.body",
        "request.method == 'post', compare it with POST",
        "request.headers['X-Token'] == 'a', use \"x-token\" instead of \"X-Token\""
    })
    void whenExpressionIsRefused_thenMessageNamesTheMistake(String expression, String message) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, expression)))
                .singleElement()
                .asString()
                .contains(message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"request.path == '/trips/' + 7", "request.path == '/a' && 'a' == 1", "1.5 < 'a'"})
    void whenTextMeetsNumber_thenMessageSaysHowToConvert(String expression) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, expression)))
                .singleElement()
                .asString()
                .contains("Write string(…) around the number, such as string(context.tripId)");
    }

    @ParameterizedTest
    @CsvSource({"LOOKUP_PARAMS, [request.body.paymentId]", "INDEX_PARAMS, [context.paymentId]"})
    void whenGroupsAreExpected_thenMessageShowsExampleThatWorks(ExpressionKind kind, String values) {
        assertThat(errorsOf(new Example(kind, "true")))
                .singleElement()
                .asString()
                .contains(values);
    }

    static Stream<Example> validExamples() throws IOException {
        return examples("valid");
    }

    static Stream<Example> refusedExamples() throws IOException {
        return Stream.concat(examples("refused"), examples("refusedOnlyByServer"));
    }

    private static List<String> errorsOf(Example example) {
        return ExpressionChecker.check(example.kind(), example.expression()).errors();
    }

    private static Stream<Example> examples(String group) throws IOException {
        try (InputStream file = ExpressionCheckerTest.class.getResourceAsStream("/expression-examples.json")) {
            JsonNode examples = JsonMapper.builder().build().readTree(file).path(group);
            assertThat(examples.size()).isPositive();
            return examples.valueStream()
                    .map(example -> new Example(
                            ExpressionKind.valueOf(example.path("kind").asString()),
                            example.path("expression").asString()));
        }
    }
}
