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
                .contains("must be a text in the expression itself", "^/bookings/[^/]+$", "startsWith()");
    }

    // The guide for agents recommends it for applications that ignore case.
    @Test
    void whenPatternIgnoresCase_thenItIsAccepted() {
        assertThat(errorsOf(
                        new Example(ExpressionKind.REQUEST_MATCHER, "request.path.matches('(?i)^/bookings/[^/]+$')")))
                .isEmpty();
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

    // The pattern has to work as it stands there, so it is tried.
    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', textBlock = """
            request.path == '/orders/:id/payment'; :id; ^/orders/[^/]+/payment$
            '/orders/*/payment' == request["path"]; *; ^/orders/[^/]+/payment$
            request.path != '/v1.0/{id}'; {id}; ^/v1\\\\.0/[^/]+$
            request.path in ['/orders', '/orders/<int:id>']; <int:id>; ^/orders/[^/]+$
            request.path.startsWith('/orders/{}/'); {}; ^/orders/[^/]+/
            request.path.endsWith('/:id?'); :id?; /[^/]+$
            request.path.contains('/{id:[0-9]+}/'); {id:[0-9]+}; /[^/]+/
            """)
    void whenPathHasPlaceholder_thenMessageNamesItAndThePatternToWrite(
            String expression, String segment, String pattern) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, expression)))
                .singleElement()
                .asString()
                .startsWith("\"" + segment + "\" in the path ")
                .contains("write {} in the path field", "request.path.matches(\"" + pattern + "\")");
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, "request.path.matches(\"" + pattern + "\")")))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/files/**", "/files/*rest", "/files/{*rest}", "/files/:rest*"})
    void whenPlaceholderIsForSeveralSegments_thenMessageDoesNotSuggestTheField(String path) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, "request.path == '" + path + "'")))
                .singleElement()
                .asString()
                .contains("write request.path.matches(\"^/files/.+$\")")
                .doesNotContain("path field");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "request.path == '/v1/users:search'",
                "request.path == '/files/*.json'",
                "request.path == '/trip-{id}'",
                "request.path == '/a/:7'",
                "request.path.endsWith(':search')",
                "request.path.contains('*')",
                "request.body.path == '/orders/:id'"
            })
    void whenSegmentOnlyContainsSuchCharacter_thenPathIsAccepted(String expression) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, expression)))
                .isEmpty();
    }

    // The backslashes are doubled, because the pattern is a text in an expression.
    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', textBlock = """
            request.path.matches('^/orders/:id$'); :id; ^/orders/[^/]+$
            request.path.matches('^/orders/:id/items/[^/]+$'); :id; ^/orders/[^/]+/items/[^/]+$
            request.path.matches('^/v1\\\\.0/:id/(pay|confirm)$'); :id; ^/v1\\\\.0/[^/]+/(pay|confirm)$
            request.path.matches('^/orders/\\\\*/<int:id>$'); *; ^/orders/[^/]+/[^/]+$
            matches(request.path, r'^\\/orders\\/<id>\\/?$'); <id>; ^\\\\/orders\\\\/[^/]+\\\\/?$
            request['path'].matches('/orders/\\\\{id\\\\}'); {id}; /orders/[^/]+
            request.path.matches('^/orders/{id}/payment$'); {id}; ^/orders/[^/]+/payment$
            request.path.matches('^/files/\\\\*\\\\*$'); **; ^/files/.+$
            """)
    void whenPatternHasPlaceholder_thenMessageSaysWhatToWriteInstead(
            String expression, String segment, String pattern) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, expression)))
                .singleElement()
                .asString()
                .startsWith("\"" + segment + "\" in the pattern ")
                .contains(" instead, as in ")
                .endsWith("request.path.matches(\"" + pattern + "\")")
                .doesNotContain("path field");
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, "request.path.matches(\"" + pattern + "\")")))
                .isEmpty();
    }

    // Some of them are what the console writes for a path such as /{}/a:id, /{}/:7 or /{}/<a><b>.
    @ParameterizedTest
    @ValueSource(
            strings = {
                "^/orders/[^/]+/.*/(a|b)/:[0-9]+$",
                "^/orders/:id?/:id+/:id*$",
                "^/orders/(:id|[0-9]+)$",
                "^/orders(/:id/x|/y)$",
                "^/orders/[/:id/]+$",
                "^/orders/[]/:id/]+$",
                "^/orders/[[:alpha:]/:id/]+$",
                "^/orders/:id/?[a-z]*$",
                "^/orders/:id/{0,1}x$",
                "^/orders/x{2}$",
                "^/[^/]+/a:id$",
                "^/[^/]+/:7$",
                "^/[^/]+/:$",
                "^/[^/]+/<a><b>$",
                "^/[^/]+/\\*2$",
                "^/[^/]+/\\*\\.json$",
                "^/[^/]+/trip-[^/]+/v1:search$"
            })
    void whenPatternCanBeRegularExpression_thenItIsAccepted(String pattern) {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, "request.path.matches(r'" + pattern + "')")))
                .isEmpty();
    }

    @Test
    void whenPatternIsForAnotherValue_thenItIsAccepted() {
        assertThat(errorsOf(new Example(ExpressionKind.REQUEST_MATCHER, "request.method.matches('^/orders/:id$')")))
                .isEmpty();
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
