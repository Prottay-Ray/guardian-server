package io.github.prottayray.guardian.server.trial;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.BlockedReason;
import io.github.prottayray.guardian.server.enums.LookupProblem;
import io.github.prottayray.guardian.server.enums.LookupResult;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.enums.TrialOutcome;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.ExpressionRead;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.HttpHeader;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.LookupValues;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.TrialRequest;
import io.github.prottayray.guardian.server.model.TrialStep;
import io.github.prottayray.guardian.server.model.TriedLookup;
import io.github.prottayray.guardian.server.model.TriedStep;
import io.github.prottayray.guardian.server.model.ValueGroup;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

// What an answer explains about a lookup. FlowExamplesTest covers which run is found.
class LookupTrialTest {

    private static final UUID PAY = new UUID(0, 1);
    private static final UUID WEBHOOK = new UUID(0, 2);
    private static final UUID CONFIRM = new UUID(0, 3);
    private static final long TTL_MS = 1_800_000;
    private static final long MUCH_LATER_MS = TTL_MS + 60_000;
    private static final String LOOKUP = "{'payment': [request.body.id]}";
    private static final String INDEX = "{'payment': [context.id]}";

    @Test
    void whenRunIsFound_thenBothSidesShowTheValue() {
        TriedStep result = last(flow(LOOKUP, INDEX), pay("p1"), pay("p2"), webhook("{\"id\": \"p1\"}"));

        assertThat(result.outcome()).isEqualTo(TrialOutcome.DONE);
        TriedLookup lookup = result.lookup();
        assertThat(lookup.result()).isEqualTo(LookupResult.FOUND);
        assertThat(lookup.searches())
                .containsExactly(new TriedLookup.Search(
                        WEBHOOK, values("p1", new ExpressionRead("request.body.id", "p1", false, false))));
        // The browser started a second run, so its cookie has that one.
        assertThat(lookup.runs())
                .containsExactly(
                        new TriedLookup.SearchedRun(
                                PAY, false, true, values("p1", new ExpressionRead("context.id", "p1", false, false))),
                        new TriedLookup.SearchedRun(
                                PAY, true, false, values("p2", new ExpressionRead("context.id", "p2", false, false))));
        assertThat(result.toString() + lookup.searches().get(0).values().groups())
                .doesNotContain("p1");
    }

    @Test
    void whenTypesDiffer_thenAnswerShowsBothValues() {
        TriedStep result = last(flow(LOOKUP, INDEX), pay("5"), webhook("{\"id\": 5}"));

        assertNotFound(result, LookupResult.NO_RUN);
        assertThat(result.lookup().searches().get(0).values().groups())
                .containsExactly(new ValueGroup("payment", List.of(5L)));
        assertThat(result.lookup().runs().get(0).values().groups())
                .containsExactly(new ValueGroup("payment", List.of("5")));
    }

    @Test
    void whenSeveralRunsHaveTheValue_thenNoneIsUsed() {
        TriedStep result = last(flow(LOOKUP, INDEX), pay("p1"), pay("p1"), webhook("{\"id\": \"p1\"}"));

        assertNotFound(result, LookupResult.SEVERAL_RUNS);
        assertThat(result.lookup().runs()).allMatch(TriedLookup.SearchedRun::found);
    }

    @Test
    void whenRequestLacksTheValue_thenReadSaysSo() {
        TriedStep result = last(flow(LOOKUP, INDEX), pay("p1"), webhook("{}"));

        assertNotFound(result, LookupResult.NO_VALUES);
        LookupValues searched = result.lookup().searches().get(0).values();
        assertThat(searched.problem()).isEqualTo(LookupProblem.EXPRESSION_FAILED);
        assertThat(searched.reads()).containsExactly(new ExpressionRead("request.body.id", null, false, true));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '`',
            value = {
                "{'payment': [request.body.id]}                  | {\"id\": \"\"}    | EMPTY_TEXT",
                "{'payment': [request.body.id]}                  | {\"id\": 1.5}     | UNSUPPORTED_VALUE",
                "{'payment': [request.body.id]}                  | {\"id\": null}    | UNSUPPORTED_VALUE",
                "{'payment': [request.body.id]}                  | {\"id\": [1]}     | UNSUPPORTED_VALUE",
                "{'payment': request.body.id}                    | {\"id\": []}      | EMPTY_GROUP",
                "has(request.body.id) ? {'p': [request.body.id]} : {} | {}           | NO_GROUPS",
                "{'payment': [request.body]}                     | {\"id\": {}}    | UNSUPPORTED_VALUE",
                "{request.body.id: ['p1']}                       | {\"id\": 1}     | UNSUPPORTED_VALUE",
                "{'a': ['1'], 'b': ['1'], 'c': ['1'], 'd': ['1'], 'e': ['1'], 'f': ['1'], 'g': ['1'], 'h': ['1'], "
                        + "'i': ['1'], 'j': ['1'], 'k': ['1']}   | {}              | TOO_MANY_GROUPS"
            })
    void whenValuesCannotBeSearched_thenAnswerSaysWhy(String lookupParams, String body, LookupProblem problem) {
        TriedStep result = last(flow(lookupParams, INDEX), pay("p1"), webhook(body));

        assertNotFound(result, LookupResult.NO_VALUES);
        assertThat(result.lookup().searches().get(0).values().problem()).isEqualTo(problem);
    }

    @Test
    void whenRunCannotBeFound_thenAnswerSaysWhy() {
        TrialStep webhook = webhook("{\"id\": \"p1\"}");

        assertThat(problemOfRun(last(flow(LOOKUP, null), pay("p1"), webhook))).isEqualTo(LookupProblem.NO_INDEX_PARAMS);
        assertThat(problemOfRun(last(flow(LOOKUP, "{'payment': [context."), pay("p1"), webhook)))
                .isEqualTo(LookupProblem.INVALID_EXPRESSION);
        assertThat(problemOfRun(last(flow(LOOKUP, "{'payment': [context.other]}"), pay("p1"), webhook)))
                .isEqualTo(LookupProblem.EXPRESSION_FAILED);
        assertThat(problemOfRun(last(flow(LOOKUP, INDEX), pay("p1"), webhook, webhook)))
                .isEqualTo(LookupProblem.ENDED);
        assertThat(problemOfRun(last(flow(LOOKUP, INDEX), pay("p1"), after(MUCH_LATER_MS, webhook))))
                .isEqualTo(LookupProblem.EXPIRED);
        assertThat(problemOfRun(last(flow(StoragePolicy.CLIENT, LOOKUP, INDEX), pay("p1"), webhook)))
                .isEqualTo(LookupProblem.IN_COOKIE);
    }

    private static LookupProblem problemOfRun(TriedStep step) {
        assertNotFound(step, LookupResult.NO_RUN);
        assertThat(step.lookup().runs()).hasSize(1);
        return step.lookup().runs().get(0).values().problem();
    }

    @Test
    void whenRunThatIsFoundCannotGoOn_thenCallerLearnsNothingButPersonDoes() {
        StageNode early = webhookStage(null, LOOKUP);
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(payStage(StoragePolicy.SERVER, INDEX), confirmStage(), early),
                List.of(new Connector(PAY, CONFIRM), new Connector(CONFIRM, WEBHOOK)));

        TriedStep result = last(graph, pay("p1"), webhook("{\"id\": \"p1\"}"));

        assertThat(result.lookup().result()).isEqualTo(LookupResult.FOUND);
        assertThat(result.rule()).isEqualTo(TrialRule.ORDER);
        assertThat(result.blockedReason()).isEqualTo(BlockedReason.FLOW_RUN_NOT_FOUND);
    }

    @Test
    void whenRunWouldGoIntoCookieAfterLookup_thenStorageIsNamed() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(
                        payStage(StoragePolicy.SERVER, INDEX),
                        webhookStage(StoragePolicy.CLIENT, LOOKUP),
                        confirmStage()),
                List.of(new Connector(PAY, WEBHOOK), new Connector(WEBHOOK, CONFIRM)));

        TriedStep result = last(graph, pay("p1"), webhook("{\"id\": \"p1\"}"));

        assertThat(result.outcome()).isEqualTo(TrialOutcome.CANNOT_TRY);
        assertThat(result.rule()).isEqualTo(TrialRule.STORAGE);
    }

    @Test
    void whenBrowserReplacesItsRun_thenOnlyThoseInRedisStay() {
        StageNode start =
                stage(CONFIRM, StoragePolicy.CLIENT, identifier("/start", ResolutionPolicy.INITIALIZE, null, null));
        FlowGraph graph = new FlowGraph(
                true,
                false,
                List.of(
                        start,
                        stage(PAY, StoragePolicy.SERVER, identifier("/pay", ResolutionPolicy.COOKIE_ONLY, null, INDEX)),
                        webhookStage(null, LOOKUP)),
                List.of(new Connector(CONFIRM, PAY), new Connector(PAY, WEBHOOK)));
        TrialStep begin = post("/start", "{}", true, null);

        TriedStep result = last(graph, begin, begin, pay("p1"), begin, pay("p2"), begin, webhook("{\"id\": \"p1\"}"));

        assertThat(result.outcome()).isEqualTo(TrialOutcome.DONE);
        assertThat(result.lookup().runs())
                .extracting(TriedLookup.SearchedRun::found)
                .containsExactly(true, false, false);
        assertThat(result.lookup().runs())
                .extracting(run -> run.values().problem())
                .containsExactly(null, null, LookupProblem.IN_COOKIE);
    }

    private static void assertNotFound(TriedStep step, LookupResult result) {
        assertThat(List.of(
                        step.outcome(),
                        step.rule(),
                        step.blockedReason(),
                        step.lookup().result()))
                .containsExactly(TrialOutcome.BLOCKED, TrialRule.RUN, BlockedReason.FLOW_RUN_NOT_FOUND, result);
    }

    private static LookupValues values(String id, ExpressionRead read) {
        return new LookupValues(List.of(new ValueGroup("payment", List.of(id))), null, List.of(read));
    }

    private static FlowGraph flow(String lookupParams, String indexParams) {
        return flow(StoragePolicy.SERVER, lookupParams, indexParams);
    }

    private static FlowGraph flow(StoragePolicy storage, String lookupParams, String indexParams) {
        return new FlowGraph(
                true,
                false,
                List.of(payStage(storage, indexParams), webhookStage(null, lookupParams)),
                List.of(new Connector(PAY, WEBHOOK)));
    }

    private static StageNode payStage(StoragePolicy storage, String indexParams) {
        return stage(PAY, storage, identifier("/pay", ResolutionPolicy.INITIALIZE, null, indexParams));
    }

    private static StageNode webhookStage(StoragePolicy storage, String lookupParams) {
        return stage(WEBHOOK, storage, identifier("/webhook", ResolutionPolicy.IDENTIFIER_ONLY, lookupParams, null));
    }

    private static StageNode confirmStage() {
        return stage(CONFIRM, StoragePolicy.SERVER, identifier("/confirm", ResolutionPolicy.COOKIE_ONLY, null, null));
    }

    private static IdentifierSpec identifier(
            String path, ResolutionPolicy policy, String lookupParams, String indexParams) {
        return new IdentifierSpec("request.path == '" + path + "'", policy, lookupParams, indexParams);
    }

    private static StageNode stage(UUID key, StoragePolicy storage, IdentifierSpec identifier) {
        Long ttlMs = storage == null ? null : TTL_MS;
        return new StageNode(key, 1L, null, storage, ttlMs, null, null, null, identifier, null);
    }

    private static TrialStep pay(String id) {
        return post("/pay", "{}", true, Map.of("id", id));
    }

    private static TrialStep webhook(String body) {
        return post("/webhook", body, false, null);
    }

    private static TrialStep after(long afterMs, TrialStep step) {
        return new TrialStep(afterMs, null, step.sendsCookie(), step.request(), null, null);
    }

    private static TrialStep post(String target, String body, boolean sendsCookie, Map<String, Object> stores) {
        List<HttpHeader> headers = List.of(new HttpHeader("Content-Type", "application/json"));
        return new TrialStep(null, null, sendsCookie, new TrialRequest("POST", target, headers, body), null, stores);
    }

    private static TriedStep last(FlowGraph graph, TrialStep... steps) {
        return FlowTrial.play(graph, null, List.of(steps)).get(steps.length - 1);
    }
}
