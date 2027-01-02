package io.github.prottayray.guardian.server.trial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.enums.BodyProblem;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.enums.TrialOutcome;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.ExpressionPart;
import io.github.prottayray.guardian.server.model.ExpressionRead;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.HttpHeader;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.MatcherEvaluation;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.TrialRequest;
import io.github.prottayray.guardian.server.model.TrialStart;
import io.github.prottayray.guardian.server.model.TrialStep;
import io.github.prottayray.guardian.server.model.TriedStep;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

// What an answer explains, and what only a flow that is not finished can cause. FlowExamplesTest covers the rules.
class FlowTrialTest {

    private static final UUID BOOK = new UUID(0, 1);
    private static final UUID PAY = new UUID(0, 2);
    private static final long BOOKING_SERVICE = 1;
    private static final long PAYMENT_SERVICE = 2;
    private static final String BOOK_MATCHER = "request.method == 'POST' && request.path == '/book'";
    private static final String PAY_MATCHER = "request.method == 'POST' && request.path == '/pay'";

    @Test
    void whenPathHasDots_thenMatcherFailsAndAnswerSaysThatPathIsMissing() {
        TriedStep result =
                tryOut(bookingFlow(null), null, post("/x/%2E%2E/book", "{}")).get(0);

        assertThat(result.outcome()).isEqualTo(TrialOutcome.BLOCKED);
        assertThat(result.rule()).isEqualTo(TrialRule.MATCHER);
        assertThat(result.request().path()).isNull();
        assertThat(result.matchers().get(0).evaluation().parts().get(1).reads())
                .containsExactly(new ExpressionRead("request.path", null, false, true));
    }

    @Test
    void whenRequestCheckFails_thenPartsSayWhatTheyRead() {
        String check = "request.body.id == context.id && request.body.amount == context.price && has(request.body.x)";
        TriedStep result =
                payAfterBooking(check, "{\"id\": \"b1\", \"amount\": 500}", Map.of("id", "b1", "price", 450));

        assertThat(result.outcome()).isEqualTo(TrialOutcome.BLOCKED);
        assertThat(result.rule()).isEqualTo(TrialRule.REQUEST_CHECK);
        List<ExpressionPart> parts = result.requestCheck().parts();
        assertThat(parts)
                .extracting(ExpressionPart::result)
                .containsExactly(EvaluationResult.TRUE, EvaluationResult.FALSE, EvaluationResult.NOT_NEEDED);
        assertThat(parts)
                .extracting(part -> check.substring(part.start(), part.end()))
                .containsExactly(check.split(" && "));
        assertThat(parts.get(1).reads())
                .containsExactly(
                        new ExpressionRead("request.body.amount", 500L, false, false),
                        new ExpressionRead("context.price", 450L, false, false));
        assertThat(parts.get(2).reads()).isEmpty();
    }

    @Test
    void whenValueIsMissing_thenReadSaysSo() {
        TriedStep result =
                payAfterBooking("request.body.items[1].id == context.id", "{\"items\": [1]}", Map.of("id", 1));

        assertThat(result.requestCheck().result()).isEqualTo(EvaluationResult.ERROR);
        assertThat(result.requestCheck().parts().get(0).reads())
                .containsExactly(
                        new ExpressionRead("request.body.items[1].id", null, false, true),
                        new ExpressionRead("context.id", 1L, false, false));
    }

    // One is false and the other one fails. Both look right, because the values look the same.
    @Test
    void whenTextMeetsNumber_thenPartSaysSo() {
        Map<String, Object> context = Map.of("id", 7);

        for (String check : List.of("request.body.id == context.id", "'/x/' + context.id == request.path")) {
            TriedStep result = payAfterBooking(check, "{\"id\": \"7\"}", context);
            assertThat(result.outcome()).isEqualTo(TrialOutcome.BLOCKED);
            assertThat(result.requestCheck().parts().get(0).mixesTextAndNumber())
                    .as(check)
                    .isTrue();
        }
        for (String check :
                List.of("request.body.id == string(context.id)", "context.id == 7", "'7' == request.body.id")) {
            TriedStep result = payAfterBooking(check, "{\"id\": \"7\"}", context);
            assertThat(result.outcome()).isEqualTo(TrialOutcome.DONE);
            assertThat(result.requestCheck().parts().get(0).mixesTextAndNumber())
                    .as(check)
                    .isFalse();
        }
    }

    @Test
    void whenExpressionReadsUnusualNames_thenReadsNameThem() {
        TriedStep result = payAfterBooking(
                "'x-shop' in request.headers || request.query['a b'] == context.id", "", Map.of("id", "b1"));

        assertThat(result.requestCheck().parts()).hasSize(1);
        assertThat(result.requestCheck().parts().get(0).reads())
                .extracting(ExpressionRead::name)
                .containsExactly("request.headers[\"x-shop\"]", "request.query[\"a b\"]", "context.id");
    }

    @Test
    void whenValueIsLong_thenOnlyItsBeginningIsShown() {
        String text = "a".repeat(501);
        TriedStep result = payAfterBooking(
                "request.body.text == context.text && size(request.body.list) == 1",
                "{\"text\": \"" + text + "\", \"list\": [\"" + "b".repeat(3000) + "\"]}",
                Map.of("text", text));

        assertThat(result.outcome()).isEqualTo(TrialOutcome.DONE);
        assertThat(result.requestCheck().parts().get(0).reads().get(0))
                .isEqualTo(new ExpressionRead("request.body.text", "a".repeat(500), true, false));
        assertThat(result.requestCheck().parts().get(1).reads())
                .containsExactly(new ExpressionRead("request.body.list", null, true, false));
    }

    @Test
    void whenOperatorsAreInTextsOrBrackets_thenExpressionIsNotSplitThere() {
        String check = "context.a == 'x && \\'y || ' /* && */ && (true || false)";
        String withComment = "context.a == '''it's && ''' && // one && two\n [1, 2].exists(i, i > 1 && i < 3)";

        assertThat(textsOf("context.a == r'\\' && context.b")).containsExactly("context.a == r'\\'", "context.b");
        assertThat(textsOf(withComment))
                .containsExactly("context.a == '''it's && '''", "// one && two\n [1, 2].exists(i, i > 1 && i < 3)");
        assertThat(textsOf("(a && b) && {'x': c && d}.x")).containsExactly("(a && b)", "{'x': c && d}.x");
        assertThat(textsOf("a && b || c")).containsExactly("a && b || c");
        assertThat(textsOf("a && b ? c : d")).containsExactly("a && b ? c : d");
    }

    @Test
    void whenNothingMatches_thenClosestMatchersComeFirst() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(
                        first(BOOK_MATCHER),
                        stage(
                                PAY,
                                BOOKING_SERVICE,
                                new IdentifierSpec(PAY_MATCHER, ResolutionPolicy.COOKIE_ONLY, null, null)),
                        stage(
                                new UUID(0, 3),
                                BOOKING_SERVICE,
                                new IdentifierSpec("request.path == '/x'", ResolutionPolicy.COOKIE_ONLY, null, null)),
                        stage(
                                new UUID(0, 4),
                                BOOKING_SERVICE,
                                new IdentifierSpec(
                                        "request.path.startsWith('/pa') && request.method == 'POST' && false",
                                        ResolutionPolicy.COOKIE_ONLY,
                                        null,
                                        null))),
                List.of());

        TriedStep result = tryOut(graph, null, post("/payment", "")).get(0);

        assertThat(result.outcome()).isEqualTo(TrialOutcome.NO_STAGE);
        assertThat(result.matchers())
                .extracting(MatcherEvaluation::stageKey)
                .containsExactly(new UUID(0, 4), BOOK, PAY);
    }

    @Test
    void whenStagesOfSeveralServicesMatch_thenServiceHasToBeChosen() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(
                        first(BOOK_MATCHER),
                        stage(
                                PAY,
                                PAYMENT_SERVICE,
                                new IdentifierSpec(BOOK_MATCHER, ResolutionPolicy.INITIALIZE, null, null))),
                List.of());

        TriedStep unclear = tryOut(graph, null, post("/book", "")).get(0);
        TriedStep chosen = tryOut(
                        graph, null, new TrialStep(null, PAYMENT_SERVICE, null, request("/book", ""), null, null))
                .get(0);

        assertThat(unclear.outcome()).isEqualTo(TrialOutcome.SEVERAL_SERVICES);
        assertThat(unclear.matchers()).hasSize(2);
        assertThat(chosen.outcome()).isEqualTo(TrialOutcome.DONE);
        assertThat(chosen.stageKey()).isEqualTo(PAY);
    }

    @Test
    void whenMatcherOfAnotherServiceFails_thenServiceThatMatchesIsTaken() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(
                        first(BOOK_MATCHER),
                        stage(
                                PAY,
                                PAYMENT_SERVICE,
                                new IdentifierSpec(
                                        "request.body.missing == 1", ResolutionPolicy.COOKIE_ONLY, null, null))),
                List.of());

        assertThat(tryOut(graph, null, post("/book", "")).get(0).stageKey()).isEqualTo(BOOK);
        assertThat(tryOut(graph, null, post("/other", "")).get(0).rule()).isEqualTo(TrialRule.MATCHER);
    }

    @Test
    void whenStageIsNotFinished_thenAnswerNamesItsSetting() {
        assertCannotTry(
                new IdentifierSpec("request.path ==", ResolutionPolicy.COOKIE_ONLY, null, null), TrialRule.MATCHER);
        assertCannotTry(new IdentifierSpec(PAY_MATCHER, null, null, null), TrialRule.RESOLUTION);
        assertCannotTry(
                new IdentifierSpec(PAY_MATCHER, ResolutionPolicy.IDENTIFIER_ONLY, null, null), TrialRule.RESOLUTION);
        assertCannotTry(
                new IdentifierSpec(PAY_MATCHER, ResolutionPolicy.COOKIE_OR_IDENTIFIER, "{'p': [request.body.}", null),
                TrialRule.RESOLUTION);
    }

    private static void assertCannotTry(IdentifierSpec identifier, TrialRule rule) {
        FlowGraph graph = new FlowGraph(
                true, false, List.of(first(BOOK_MATCHER), stage(PAY, BOOKING_SERVICE, identifier)), List.of());

        TriedStep result = tryOut(graph, null, post("/pay", "")).get(0);

        assertThat(List.of(result.outcome(), result.stageKey(), result.rule()))
                .containsExactly(TrialOutcome.CANNOT_TRY, PAY, rule);
    }

    @Test
    void whenStorageIsMissing_thenRunCannotGoOn() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(
                        new StageNode(BOOK, 1L, null, null, null, null, null, null, starting(BOOK_MATCHER), null),
                        paying(null)),
                List.of(new Connector(BOOK, PAY)));

        TriedStep result = tryOut(graph, null, post("/book", "")).get(0);

        assertThat(result.outcome()).isEqualTo(TrialOutcome.CANNOT_TRY);
        assertThat(result.rule()).isEqualTo(TrialRule.STORAGE);
        assertThat(result.runAfter()).isNull();
        assertInvalid(() -> tryOut(graph, new TrialStart(BOOK, null), post("/pay", "")));
    }

    @Test
    void whenCheckHasMistake_thenItCannotBeTried() {
        TriedStep broken = payAfterBooking("request.body.id == ", "", Map.of());

        assertThat(broken.outcome()).isEqualTo(TrialOutcome.CANNOT_TRY);
        assertThat(broken.rule()).isEqualTo(TrialRule.REQUEST_CHECK);
        assertThat(broken.requestCheck()).isNull();
        assertThat(broken.runAfter().stageKey()).isEqualTo(BOOK);
    }

    @Test
    void whenRunIsExpired_thenStepSaysSo() {
        TrialStep late = new TrialStep(1_806_000L, null, true, request("/pay", ""), null, null);

        TriedStep result =
                tryOut(bookingFlow(null), new TrialStart(BOOK, null), late).get(0);

        assertThat(result.rule()).isEqualTo(TrialRule.RUN);
        assertThat(result.runExpired()).isTrue();
    }

    @Test
    void whenContextKeysRemoveValues_thenTheyAreNamed() {
        StageNode start = new StageNode(
                BOOK, 1L, null, StoragePolicy.CLIENT, 60_000L, List.of("id"), null, null, starting(BOOK_MATCHER), null);
        FlowGraph graph = new FlowGraph(true, false, List.of(start, paying(null)), List.of(new Connector(BOOK, PAY)));
        TrialStep step =
                new TrialStep(null, null, null, request("/book", ""), null, Map.of("id", "b1", "email", "a@b.c"));

        TriedStep result = tryOut(graph, null, step).get(0);

        assertThat(result.removedFromContext()).containsExactly("email");
        assertThat(result.runAfter().context()).isEqualTo(Map.of("id", "b1"));
    }

    @Test
    void whenBodyCannotBeRead_thenRequestSaysWhy() {
        FlowGraph graph = bookingFlow(null);

        assertThat(bodyProblemOf(graph, "application/json", "{\"a\": 1, \"a\": 2}"))
                .isEqualTo(BodyProblem.INVALID_JSON);
        assertThat(bodyProblemOf(graph, "text/xml", "<a/>")).isEqualTo(BodyProblem.UNSUPPORTED_TYPE);
        assertThat(bodyProblemOf(graph, "text/xml", "")).isNull();
    }

    private static BodyProblem bodyProblemOf(FlowGraph graph, String type, String body) {
        TrialRequest request = new TrialRequest("POST", "/book", List.of(new HttpHeader("Content-Type", type)), body);
        return tryOut(graph, null, new TrialStep(null, null, null, request, null, null))
                .get(0)
                .request()
                .bodyProblem();
    }

    @Test
    void whenExpressionsNeedTooMuchWork_thenCallIsRefusedWithStage() {
        String check = "request.body.text.matches('[a-z]{400}x')";
        String body = "{\"text\": \"" + "a".repeat(10_000) + "\"}";
        TrialStep[] steps = new TrialStep[10];
        Arrays.fill(steps, post("/pay", body));

        assertThatThrownBy(() -> tryOut(bookingFlow(check), new TrialStart(BOOK, null), steps))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getCode()).isEqualTo(ErrorCode.TOO_MUCH_WORK);
                    assertThat(exception.getProperties()).containsEntry("stageKey", PAY);
                });
    }

    // The list grows with every round. Counting all of it each time would be too much work.
    @Test
    void whenLoopCollectsValues_thenOnlyNewOnesCount() {
        String body = "{\"items\": [" + "1,".repeat(4_999) + "1]}";

        TriedStep result = payAfterBooking("request.body.items.map(item, item + 1).size() == 5000", body, Map.of());

        assertThat(result.requestCheck().result()).isEqualTo(EvaluationResult.TRUE);
    }

    @Test
    void whenLoopNeedsTooMuchWork_thenItEndsWithError() {
        String body = "{\"text\": \"" + "a".repeat(10_000) + "\", \"items\": [" + "1,".repeat(999) + "1]}";

        TriedStep result = payAfterBooking("request.body.items.all(item, request.body.text != 'b')", body, Map.of());

        assertThat(result.outcome()).isEqualTo(TrialOutcome.BLOCKED);
        assertThat(result.requestCheck().result()).isEqualTo(EvaluationResult.ERROR);
    }

    // Each program stays in memory until the call ends, even when nothing is evaluated.
    @Test
    void whenPatternsOfAllStagesAreLarge_thenCallIsRefused() {
        List<StageNode> stages = IntStream.range(0, 100)
                .mapToObj(number -> stage(
                        new UUID(1, number),
                        BOOKING_SERVICE,
                        starting("false && request.path.matches('^/" + number + "([a-z]{1000}){8}$')")))
                .toList();

        assertThatThrownBy(() -> tryOut(new FlowGraph(true, false, stages, List.of()), null, post("/pay", "")))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo(ErrorCode.TOO_MUCH_WORK));
    }

    @Test
    void whenValuesCannotBeUsed_thenCallIsRefused() {
        FlowGraph graph = bookingFlow(null);
        Map<String, Object> withNull = new HashMap<>();
        withNull.put("id", null);

        assertInvalid(() -> tryOut(graph, new TrialStart(new UUID(0, 9), null), post("/pay", "")));
        assertInvalid(() -> tryOut(graph, new TrialStart(PAY, null), post("/pay", "")));
        assertInvalid(() -> tryOut(graph, new TrialStart(BOOK, withNull), post("/pay", "")));
        assertInvalid(() -> tryOut(graph, null, post("/pay%zz", "")));
        assertInvalid(() -> tryOut(graph, null, post("/pay?a=%zz", "")));
        TrialStep[] steps = new TrialStep[5];
        Arrays.fill(steps, post("/pay", "x".repeat(60_000)));
        assertInvalid(() -> tryOut(graph, null, steps));
    }

    private static void assertInvalid(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        ApiException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
    }

    private static List<String> textsOf(String source) {
        return ConditionSplitter.split(source).stream()
                .map(section -> source.substring(section.start(), section.end()))
                .toList();
    }

    private static TriedStep payAfterBooking(String check, String body, Map<String, Object> context) {
        return tryOut(bookingFlow(check), new TrialStart(BOOK, context), post("/pay", body))
                .get(0);
    }

    private static FlowGraph bookingFlow(String check) {
        return new FlowGraph(
                true, false, List.of(first(BOOK_MATCHER), paying(check)), List.of(new Connector(BOOK, PAY)));
    }

    private static StageNode first(String matcher) {
        return new StageNode(
                BOOK,
                BOOKING_SERVICE,
                null,
                StoragePolicy.CLIENT,
                1_800_000L,
                null,
                null,
                null,
                starting(matcher),
                null);
    }

    private static IdentifierSpec starting(String matcher) {
        return new IdentifierSpec(matcher, ResolutionPolicy.INITIALIZE, null, null);
    }

    private static StageNode paying(String check) {
        IdentifierSpec identifier = new IdentifierSpec(PAY_MATCHER, ResolutionPolicy.COOKIE_ONLY, null, null);
        ValidatorSpec validator = new ValidatorSpec(null, null, null, 1, check, null);
        return new StageNode(PAY, BOOKING_SERVICE, null, null, null, null, null, null, identifier, validator);
    }

    private static StageNode stage(UUID key, long serviceId, IdentifierSpec identifier) {
        return new StageNode(key, serviceId, null, null, null, null, null, null, identifier, null);
    }

    private static TrialStep post(String target, String body) {
        return new TrialStep(null, null, null, request(target, body), null, null);
    }

    private static TrialRequest request(String target, String body) {
        return new TrialRequest("POST", target, List.of(new HttpHeader("Content-Type", "application/json")), body);
    }

    private static List<TriedStep> tryOut(FlowGraph graph, TrialStart start, TrialStep... steps) {
        return FlowTrial.play(graph, start, List.of(steps));
    }
}
