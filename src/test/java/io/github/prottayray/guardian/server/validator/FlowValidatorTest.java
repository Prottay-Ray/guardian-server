package io.github.prottayray.guardian.server.validator;

import static io.github.prottayray.guardian.server.support.BookingFlow.COMPLETE;
import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.INITIATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.PROCESS;
import static io.github.prottayray.guardian.server.support.BookingFlow.VERIFY;
import static io.github.prottayray.guardian.server.support.BookingFlow.withConnector;
import static io.github.prottayray.guardian.server.support.BookingFlow.withIdentifier;
import static io.github.prottayray.guardian.server.support.BookingFlow.withName;
import static io.github.prottayray.guardian.server.support.BookingFlow.withStage;
import static io.github.prottayray.guardian.server.support.BookingFlow.withStorage;
import static io.github.prottayray.guardian.server.support.BookingFlow.withValidator;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.Wording;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FlowValidatorTest {

    private static final long SERVICE = 1;
    private static final ServiceAvailability ALL_ACTIVE =
            new ServiceAvailability(Set.of(SERVICE), Set.of(SERVICE), Set.of(SERVICE));

    private final FlowGraph valid = BookingFlow.graph(SERVICE);

    @Test
    void whenFlowIsComplete_thenThereAreNoIssues() {
        ValidationReport report = validate(valid);

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void whenGraphIsEmpty_thenStartAndEndAreMissing() {
        assertThat(codes(FlowGraph.empty())).containsExactlyInAnyOrder(IssueCode.START_COUNT, IssueCode.NO_END);
    }

    @Test
    void whenFlowHasSingleStage_thenItIsRejected() {
        FlowGraph graph = new FlowGraph(true, false, List.of(valid.stages().get(0)), List.of());

        assertThat(codes(graph)).contains(IssueCode.START_COUNT, IssueCode.NO_END);
    }

    @Test
    void whenFlowBranchesMergesAndLoops_thenItIsValid() {
        FlowGraph graph = withConnector(valid, CREATE, COMPLETE);
        graph = withConnector(graph, INITIATE, INITIATE);
        graph = withStage(
                graph, INITIATE, stage -> withValidator(stage, new ValidatorSpec(0L, null, 1, null, null, null)));

        assertThat(codes(graph)).isEmpty();
    }

    @Test
    void whenFlowHasTwoStarts_thenMessageNamesThem() {
        List<Connector> connectors = List.of(new Connector(CREATE, COMPLETE), new Connector(INITIATE, COMPLETE));

        assertThat(messages(new FlowGraph(true, false, valid.stages(), connectors)))
                .anySatisfy(
                        message -> assertThat(message).contains("has 2: \"Create booking\", \"Initiate payment\"."));
    }

    @Test
    void whenStageIsRejected_thenMessageSaysWhatToChange() {
        ValidatorSpec atLeastTwice = new ValidatorSpec(0L, null, 2, null, null, null);
        FlowGraph repeating = withStage(valid, INITIATE, stage -> withValidator(stage, atLeastTwice));
        FlowGraph withoutStorage = withStage(valid, CREATE, stage -> withStorage(stage, null, 1L));

        assertThat(messages(repeating))
                .singleElement()
                .asString()
                .contains("Set \"At least\" and \"At most\" to 1, or connect the stage to itself");
        assertThat(messages(withConnector(valid, INITIATE, INITIATE)))
                .singleElement()
                .asString()
                .contains("Set \"At most\" to 2 or more", "or remove the connector");
        assertThat(messages(withoutStorage))
                .singleElement()
                .asString()
                .contains("client-side storage", "server-side storage");
    }

    @Test
    void whenStageIsDisconnected_thenItIsUnreachable() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                valid.stages(),
                List.of(
                        new Connector(CREATE, INITIATE),
                        new Connector(INITIATE, PROCESS),
                        new Connector(PROCESS, VERIFY)));

        assertThat(validate(graph).errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo(IssueCode.UNREACHABLE);
            assertThat(issue.stageKey()).isEqualTo(COMPLETE);
        });
    }

    @Test
    void whenCycleHasNoExit_thenPathToEndIsMissing() {
        FlowGraph graph = new FlowGraph(
                true,
                false,
                valid.stages(),
                List.of(
                        new Connector(CREATE, INITIATE),
                        new Connector(INITIATE, PROCESS),
                        new Connector(PROCESS, INITIATE),
                        new Connector(CREATE, VERIFY),
                        new Connector(VERIFY, COMPLETE)));

        assertThat(validate(graph).errors())
                .filteredOn(issue -> issue.code() == IssueCode.NO_PATH_TO_END)
                .extracting(ValidationIssue::stageKey)
                .containsExactlyInAnyOrder(INITIATE, PROCESS);
    }

    @Test
    void whenServiceIsInactive_thenFlowIsRejected() {
        assertThat(FlowValidator.validate(valid, new ServiceAvailability(Set.of(SERVICE), Set.of(), Set.of(SERVICE)))
                        .errors())
                .extracting(ValidationIssue::code)
                .containsOnly(IssueCode.INACTIVE_SERVICE);
    }

    @Test
    void whenServiceIsNotAssignedToProject_thenFlowIsRejected() {
        ServiceAvailability notAssigned = new ServiceAvailability(Set.of(SERVICE), Set.of(SERVICE), Set.of());

        assertThat(FlowValidator.validate(valid, notAssigned).errors())
                .extracting(ValidationIssue::code)
                .containsOnly(IssueCode.SERVICE_NOT_IN_PROJECT);
    }

    @Test
    void whenStartDoesNotInitialize_thenResolutionIsRejected() {
        FlowGraph graph = withStage(
                valid,
                CREATE,
                stage -> withIdentifier(
                        stage, new IdentifierSpec("request.path == \"/x\"", ResolutionPolicy.COOKIE_ONLY, null, null)));

        assertThat(codes(graph)).containsExactly(IssueCode.INVALID_RESOLUTION);
    }

    @Test
    void whenIntermediateStageHasNoStorage_thenStorageAndTtlAreRequired() {
        FlowGraph graph = withStage(valid, CREATE, stage -> withStorage(stage, null, null));

        assertThat(validate(graph).errors())
                .extracting(ValidationIssue::field)
                .containsExactlyInAnyOrder("storagePolicy", "ttlMs");
    }

    @Test
    void whenClientStorageLastsTooLong_thenServerStorageIsSuggested() {
        long day = Duration.ofHours(24).toMillis();

        assertThat(codes(withStage(valid, CREATE, stage -> withStorage(stage, StoragePolicy.CLIENT, day))))
                .isEmpty();
        assertThat(codes(withStage(valid, INITIATE, stage -> withStorage(stage, StoragePolicy.SERVER, day + 1))))
                .isEmpty();
        assertThat(validate(withStage(valid, CREATE, stage -> withStorage(stage, StoragePolicy.CLIENT, day + 1)))
                        .errors())
                .singleElement()
                .satisfies(issue -> {
                    assertThat(issue.code()).isEqualTo(IssueCode.INVALID_STORAGE);
                    assertThat(issue.field()).isEqualTo("ttlMs");
                    assertThat(issue.message()).contains("use server-side storage");
                });
    }

    @ParameterizedTest
    @CsvSource({"CLIENT, 3, true", "CLIENT, , false", "SERVER, 3, false"})
    void whenMaximumOfRepetitionsIsChosen_thenOnlyClientStorageGetsWarning(
            StoragePolicy policy, Integer maximum, boolean warned) {
        FlowGraph repeating = withStage(
                withConnector(BookingFlow.graphWithoutContext(SERVICE), VERIFY, VERIFY),
                VERIFY,
                stage -> withValidator(
                        withStorage(stage, policy, 1000L), new ValidatorSpec(0L, null, 1, maximum, null, null)));

        ValidationReport report = validate(repeating);

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings().stream().map(ValidationIssue::code).toList())
                .isEqualTo(warned ? List.of(IssueCode.INEXACT_REPETITION) : List.of());
    }

    @Test
    void whenOnlyOneBranchUsesServer_thenWarningIsReported() {
        FlowGraph branching = withConnector(valid, CREATE, COMPLETE);

        assertThat(warnings(branching)).containsExactly(tuple(CREATE, IssueCode.INEXACT_BRANCH));
        // The way that the message names, which does not lead to another warning.
        assertThat(warnings(withStage(branching, COMPLETE, stage -> withStorage(stage, StoragePolicy.SERVER, null))))
                .isEmpty();
        assertThat(warnings(withStage(branching, CREATE, stage -> withStorage(stage, StoragePolicy.SERVER, 1000L))))
                .containsExactly(tuple(CREATE, IssueCode.SERVER_STORAGE_AT_START));
    }

    @Test
    void whenNoBranchUsesServer_thenThereIsNoWarning() {
        FlowGraph branching = withConnector(BookingFlow.graphWithoutContext(SERVICE), CREATE, COMPLETE);
        for (UUID key : List.of(INITIATE, PROCESS, VERIFY)) {
            branching = withStage(branching, key, stage -> withStorage(stage, StoragePolicy.CLIENT, 1000L));
        }

        assertThat(warnings(branching)).isEmpty();
    }

    @Test
    void whenStageOnlyRepeatsBeforeServer_thenItIsNoBranch() {
        FlowGraph repeating = withStage(
                withConnector(BookingFlow.graphWithoutContext(SERVICE), INITIATE, INITIATE),
                INITIATE,
                stage -> withValidator(
                        withStorage(stage, StoragePolicy.CLIENT, 1000L),
                        new ValidatorSpec(0L, null, 1, null, null, null)));

        assertThat(warnings(repeating)).isEmpty();
    }

    @Test
    void whenFirstStageUsesServer_thenWarningNamesTheWayOut() {
        FlowGraph graph = withStage(valid, CREATE, stage -> withStorage(stage, StoragePolicy.SERVER, 1000L));

        assertThat(codes(graph)).isEmpty();
        assertThat(validate(graph).warnings()).singleElement().satisfies(issue -> {
            assertThat(issue.code()).isEqualTo(IssueCode.SERVER_STORAGE_AT_START);
            assertThat(issue.stageKey()).isEqualTo(CREATE);
            assertThat(issue.field()).isEqualTo("storagePolicy");
            assertThat(issue.message())
                    .contains("fill it", "Use client-side storage", "server-side storage from the first critical one");
        });
    }

    @Test
    void whenLookupIsFollowedByClientStorage_thenItIsRejected() {
        FlowGraph graph = withStage(valid, VERIFY, stage -> withStorage(stage, StoragePolicy.CLIENT, 1000L));

        assertThat(codes(graph)).containsExactly(IssueCode.COOKIE_AFTER_LOOKUP);
        assertThat(FlowValidator.validateFinalized(graph, ALL_ACTIVE).isValid()).isFalse();
    }

    // A rule that is added later must not stop anybody from going back to a version that worked.
    @Test
    void whenVersionIsFinalized_thenOnlyRulesAgainstHarmCountAgain() {
        FlowGraph broken = withStage(
                withStage(valid, VERIFY, stage -> withStorage(stage, null, null)),
                CREATE,
                stage -> withIdentifier(
                        stage, new IdentifierSpec("no expression (", ResolutionPolicy.INITIALIZE, null, null)));

        assertThat(validate(broken).isValid()).isFalse();
        assertThat(FlowValidator.validateFinalized(broken, ALL_ACTIVE).isValid())
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Create booking", " CREATE Booking "})
    void whenStagesHaveTheSameName_thenOnlyNewVersionIsRejected(String name) {
        FlowGraph graph = withStage(valid, VERIFY, stage -> withName(stage, name));

        assertThat(validate(graph).errors())
                .extracting(ValidationIssue::stageKey, ValidationIssue::code, ValidationIssue::field)
                .containsExactly(
                        tuple(CREATE, IssueCode.DUPLICATE_NAME, "name"),
                        tuple(VERIFY, IssueCode.DUPLICATE_NAME, "name"));
        assertThat(FlowValidator.validateFinalized(graph, ALL_ACTIVE).isValid()).isTrue();
        assertThat(DraftValidator.validate(graph, ALL_ACTIVE).isValid()).isTrue();
    }

    @Test
    void whenLastStageUsesServer_thenItCountsOnceAndKeepsNothingElse() {
        FlowGraph graph = withStage(valid, COMPLETE, stage -> withStorage(stage, StoragePolicy.SERVER, null));
        FlowGraph indexed = withStage(
                graph,
                COMPLETE,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec(
                                stage.identifier().requestMatcher(),
                                ResolutionPolicy.COOKIE_ONLY,
                                null,
                                "{'payment': [context.paymentId]}")));

        assertThat(validate(graph).errors()).isEmpty();
        assertThat(validate(graph).warnings()).isEmpty();
        assertThat(codes(indexed)).containsExactly(IssueCode.INVALID_STORAGE);
        for (StoragePolicy policy : new StoragePolicy[] {StoragePolicy.CLIENT, StoragePolicy.SERVER, null}) {
            assertThat(codes(withStage(valid, COMPLETE, stage -> withStorage(stage, policy, 1L))))
                    .containsExactly(IssueCode.INVALID_STORAGE);
        }
        assertThat(codes(withStage(valid, COMPLETE, stage -> withStorage(stage, StoragePolicy.CLIENT, null))))
                .containsExactly(IssueCode.INVALID_STORAGE);
    }

    @Test
    void whenStageRepeatsWithoutSelfConnector_thenItIsRejected() {
        FlowGraph graph = withStage(
                valid, INITIATE, stage -> withValidator(stage, new ValidatorSpec(0L, null, 1, 3, null, null)));

        assertThat(codes(graph)).containsExactly(IssueCode.INVALID_REPETITION);
    }

    @Test
    void whenMaximumOfRepetitionsIsMissing_thenOnlyStageThatIsMeantToRepeatNeedsConnector() {
        ValidatorSpec once = new ValidatorSpec(null, null, null, null, null, null);
        ValidatorSpec atLeastTwice = new ValidatorSpec(null, null, 2, null, null, null);

        assertThat(codes(withStage(valid, INITIATE, stage -> withValidator(stage, once))))
                .isEmpty();
        assertThat(codes(withStage(valid, INITIATE, stage -> withValidator(stage, atLeastTwice))))
                .containsExactly(IssueCode.INVALID_REPETITION);
    }

    @Test
    void whenSelfConnectedStageCannotRepeat_thenItIsRejected() {
        assertThat(codes(withConnector(valid, INITIATE, INITIATE))).containsExactly(IssueCode.INVALID_REPETITION);
    }

    @Test
    void whenTtlOrDelayIsLongerThanRun_thenItIsRejected() {
        long run = Duration.ofDays(30).toMillis();

        assertThat(codes(withStage(valid, INITIATE, stage -> withStorage(stage, StoragePolicy.SERVER, run))))
                .isEmpty();
        assertThat(codes(withStage(valid, INITIATE, stage -> withStorage(stage, StoragePolicy.SERVER, run + 1))))
                .containsExactly(IssueCode.INVALID_STORAGE);
        assertThat(codes(withStage(valid, CREATE, stage -> withStorage(stage, StoragePolicy.CLIENT, run + 1))))
                .containsExactly(IssueCode.INVALID_STORAGE);
        assertThat(codes(withDelays(0L, run))).isEmpty();
        assertThat(codes(withDelays(0L, run + 1))).containsExactly(IssueCode.INVALID_TIMING);
        assertThat(codes(withDelays(run, null))).containsExactly(IssueCode.INVALID_TIMING);
    }

    @Test
    void whenMinimumDelayOutlivesPreviousTtl_thenItIsRejected() {
        FlowGraph graph = withStage(
                valid, INITIATE, stage -> withValidator(stage, new ValidatorSpec(300_000L, null, 1, 1, null, null)));

        assertThat(codes(graph)).containsExactly(IssueCode.INVALID_TIMING);
    }

    @Test
    void whenLookupGroupIsNotIndexedByPredecessor_thenItIsRejected() {
        FlowGraph graph = withStage(
                valid,
                VERIFY,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec(
                                "request.path == \"/x\"",
                                ResolutionPolicy.IDENTIFIER_ONLY,
                                "{\"other\": [request.body.paymentId]}",
                                null)));

        assertThat(codes(graph)).containsExactly(IssueCode.UNRESOLVABLE_LOOKUP);
    }

    @Test
    void whenLookupTupleSizeDiffers_thenItIsRejected() {
        FlowGraph graph = withStage(
                valid,
                VERIFY,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec(
                                "request.path == \"/x\"",
                                ResolutionPolicy.IDENTIFIER_ONLY,
                                "{\"payment\": [request.body.a, request.body.b]}",
                                null)));

        assertThat(codes(graph)).containsExactly(IssueCode.UNRESOLVABLE_LOOKUP);
    }

    @Test
    void whenClientPredecessorIsAdded_thenOnlyCookieFallbackResolvesIt() {
        FlowGraph identifierOnly = withConnector(valid, CREATE, VERIFY);
        FlowGraph withFallback = withStage(
                identifierOnly,
                VERIFY,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec(
                                "request.path == \"/x\"",
                                ResolutionPolicy.COOKIE_OR_IDENTIFIER,
                                "{\"payment\": [request.body.paymentId]}",
                                null)));

        assertThat(codes(identifierOnly)).containsExactly(IssueCode.UNRESOLVABLE_LOOKUP);
        assertThat(codes(withFallback)).isEmpty();
    }

    @Test
    void whenIndexIsUsedWithClientStorage_thenItIsRejected() {
        FlowGraph graph = withStage(
                valid,
                CREATE,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec(
                                "request.path == \"/x\"", ResolutionPolicy.INITIALIZE, null, "{\"a\": [context.a]}")));

        assertThat(codes(graph)).containsExactly(IssueCode.INVALID_STORAGE);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "request.method ==",
                "request.method",
                "context.bookingId == 1",
                "request.metod == \"POST\"",
                "request.route == \"/bookings\"",
                "request[\"route\"] == \"/bookings\"",
                "request.method == \"HEAD\"",
                "request.path == \"/bookings/\"",
                "\"/bookings/\" == request[\"path\"]",
                "unknown == 1"
            })
    void whenRequestMatcherIsInvalid_thenExpressionIsRejected(String expression) {
        FlowGraph graph = withStage(
                valid,
                CREATE,
                stage ->
                        withIdentifier(stage, new IdentifierSpec(expression, ResolutionPolicy.INITIALIZE, null, null)));

        assertThat(codes(graph)).containsExactly(IssueCode.INVALID_EXPRESSION);
    }

    @Test
    void whenValidatorsUseTheirDocumentedInputs_thenTheyCompile() {
        FlowGraph graph = withStage(
                valid,
                INITIATE,
                stage -> withValidator(
                        stage,
                        new ValidatorSpec(
                                0L,
                                null,
                                1,
                                1,
                                "has(request.body.amount) && request.body.amount == context.amount",
                                "response.statusCode >= 200 && response.statusCode < 300")));

        assertThat(codes(graph)).isEmpty();
    }

    @Test
    void whenGroupsAreComputed_thenWarningIsReported() {
        FlowGraph graph = withStage(
                valid,
                VERIFY,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec(
                                "request.path == \"/x\"",
                                ResolutionPolicy.IDENTIFIER_ONLY,
                                "has(request.body.paymentId) ? {\"payment\": [request.body.paymentId]} : {}",
                                null)));

        assertThat(codes(graph)).isEmpty();
        assertThat(validate(graph).warnings())
                .extracting(ValidationIssue::code)
                .containsExactly(IssueCode.UNVERIFIED_GROUPS);
    }

    @Test
    void whenMatchersAreIdentical_thenWarningIsReported() {
        IdentifierSpec create = valid.stages().get(0).identifier();
        FlowGraph graph = withStage(
                valid,
                COMPLETE,
                stage -> withIdentifier(
                        stage, new IdentifierSpec(create.requestMatcher(), ResolutionPolicy.COOKIE_ONLY, null, null)));

        assertThat(validate(graph).warnings())
                .extracting(ValidationIssue::stageKey)
                .containsExactly(CREATE, COMPLETE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "request.body.type == \"booking\"", "request.headers[\"path\"] == \"x\""})
    void whenMatcherTestsNeitherMethodNorPath_thenWarningIsReported(String matcher) {
        ValidationReport report = validate(withMatcher(matcher));

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).singleElement().satisfies(issue -> {
            assertThat(issue.code()).isEqualTo(IssueCode.BROAD_MATCHER);
            assertThat(issue.stageKey()).isEqualTo(CREATE);
            assertThat(issue.field()).isEqualTo("identifier.requestMatcher");
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "request.method == \"POST\" && request.body.a == 1",
                "request[\"path\"].startsWith(\"/a/\")",
                "request.path == \"/\"",
                "request.method != \"HEAD\""
            })
    void whenMatcherTestsMethodOrPath_thenThereAreNoIssues(String matcher) {
        assertThat(validate(withMatcher(matcher))).isEqualTo(new ValidationReport(List.of(), List.of()));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = ';',
            value = {
                "request.path.matches('^/rentals/[0-9]+/deposit$'); [0-9]+",
                "request.method == 'POST' && request.path.matches('^/rentals/[0-9]+$'); [0-9]+",
                "matches(request.path, r'^/rentals/\\d+/?$'); \\d+",
                "request['path'].matches('^/rentals/[0-9]{1,10}$'); [0-9]{1,10}",
                "request.path.matches('^/rentals/[1-9][0-9]*/deposit'); [1-9][0-9]*",
                "request.path.matches('^/rentals/(0|[1-9][0-9]*)$'); (0|[1-9][0-9]*)",
                "request.path.matches('^/v2/(rentals|tours)/(?:[[:digit:]]+)$'); (?:[[:digit:]]+)",
                "request.path.matches('^/[^/]+/2[0-9]{3}$'); 2[0-9]{3}",
                "request.method == 'POST' && request.segments[1].matches('^[0-9]+$'); [0-9]+",
                "request.method == 'POST' && matches(request.segments[1], '^[0-9]+$'); [0-9]+"
            })
    void whenPartOfPathOnlyFitsDigits_thenWarningSaysWhatToWrite(String matcher, String part) {
        ValidationReport report = validate(withMatcher(matcher));

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).singleElement().satisfies(issue -> {
            assertThat(issue.code()).isEqualTo(IssueCode.INVALID_EXPRESSION);
            assertThat(issue.stageKey()).isEqualTo(CREATE);
            assertThat(issue.field()).isEqualTo("identifier.requestMatcher");
            assertThat(issue.message())
                    .isEqualTo("\"" + part + "\" in the path only fits digits, but an application can also read a "
                            + "number from +7 or 0x7. Such a request would not be checked. Use [^/]+ instead");
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "request.path.matches('^/rentals/[^/]+/deposit$')",
                "request.path.matches('^/v2/rentals/2024$')",
                "request.path.matches('^/v[0-9]+/rentals/[^/]+$')",
                "request.path.matches('^/rentals/[0-9]+-[a-z]+$')",
                "request.path.matches('^/rentals/([0-9]+|new)$')",
                "request.path.matches('^/rentals/[^0-9]+$')",
                "request.path.matches('^/rentals/[0-9a-f]{8}-[0-9a-f]{4}$')",
                "request.path.matches('[0-9]+$')",
                "request.path.startsWith('/rentals/') && !request.path.matches('^/rentals/[0-9]+$')",
                "request.path.startsWith('/a/') && !(request.path.matches('^/a/[0-9]+$') || request.body.x == 1)",
                "request.method == 'POST' && request.segments[1].matches('^[^/]+$')",
                "request.method == 'POST' && request.segments[1].matches('[0-9]+')",
                "request.path == '/a' && request.body.code.matches('^[0-9]+$')",
                "request.path == '/a' && request.body.link.matches('^/rentals/[0-9]+$')",
                "request.path == '/a' && request.headers['x-id'].matches('^[0-9]+$')",
                "request.path == '/a' && request.query.id[0].matches('^[0-9]+$')"
            })
    void whenPathFitsMoreThanDigitsOrValueIsNoPath_thenThereAreNoIssues(String matcher) {
        assertThat(validate(withMatcher(matcher))).isEqualTo(new ValidationReport(List.of(), List.of()));
    }

    // What does not fit there is blocked, so nothing gets around the flow.
    @Test
    void whenRequestCheckOnlyFitsDigits_thenThereIsNoWarning() {
        FlowGraph graph = withStage(
                valid,
                COMPLETE,
                stage -> withValidator(
                        stage, new ValidatorSpec(0L, null, 1, 1, "request.path.matches('^/a/[0-9]+$')", null)));

        assertThat(validate(graph)).isEqualTo(new ValidationReport(List.of(), List.of()));
    }

    @Test
    void whenContextIsNotPropagated_thenEveryUseOfItIsRejected() {
        FlowGraph graph = withStage(
                new FlowGraph(false, false, valid.stages(), valid.connectors()),
                COMPLETE,
                stage -> withValidator(
                        stage,
                        new ValidatorSpec(
                                0L,
                                null,
                                1,
                                1,
                                "request.body.id == context.id",
                                "has(context.id) && response.statusCode < 300")));

        assertThat(validate(graph).errors())
                .allSatisfy(issue -> assertThat(issue.code()).isEqualTo(IssueCode.CONTEXT_NOT_PROPAGATED))
                .extracting(ValidationIssue::stageKey, ValidationIssue::field)
                .containsExactlyInAnyOrder(
                        tuple(INITIATE, "identifier.indexParams"),
                        tuple(PROCESS, "identifier.resolutionPolicy"),
                        tuple(PROCESS, "identifier.indexParams"),
                        tuple(VERIFY, "identifier.resolutionPolicy"),
                        tuple(COMPLETE, "validator.requestValidator"),
                        tuple(COMPLETE, "validator.responseValidator"));
    }

    @Test
    void whenContextIsNotPropagatedAndNotUsed_thenFlowIsValid() {
        assertThat(codes(BookingFlow.graphWithoutContext(SERVICE))).isEmpty();
    }

    @Test
    void whenStartStageHasDelay_thenItIsRejected() {
        FlowGraph graph =
                withStage(valid, CREATE, stage -> withValidator(stage, new ValidatorSpec(1L, null, 1, 1, null, null)));

        assertThat(codes(graph)).containsExactly(IssueCode.INVALID_TIMING);
    }

    @Test
    void whenMaximumDelayOutlivesPreviousTtl_thenWarningIsReported() {
        FlowGraph graph = withStage(
                valid, INITIATE, stage -> withValidator(stage, new ValidatorSpec(0L, 300_001L, 1, 1, null, null)));

        assertThat(codes(graph)).isEmpty();
        assertThat(validate(graph).warnings())
                .extracting(ValidationIssue::code)
                .containsExactly(IssueCode.INVALID_TIMING);
    }

    @ParameterizedTest
    @CsvSource({
        "CLIENT, 1, true",
        "CLIENT, 5000, true",
        "CLIENT, 5001, false",
        "CLIENT, 0, false",
        "SERVER, 5000, false"
    })
    void whenEarliestTimeIsWithinTolerance_thenOnlyClientStorageBeforeItGetsWarning(
            StoragePolicy before, long minimum, boolean warned) {
        FlowGraph graph = withStage(
                withStage(valid, INITIATE, stage -> withStorage(stage, before, 60_000L)),
                PROCESS,
                stage -> withValidator(stage, new ValidatorSpec(minimum, null, 1, 1, null, null)));

        List<ValidationIssue> timing = validate(graph).warnings().stream()
                .filter(issue -> issue.code() == IssueCode.INVALID_TIMING)
                .toList();

        assertThat(timing).hasSize(warned ? 1 : 0).allSatisfy(issue -> {
            assertThat(issue.stageKey()).isEqualTo(PROCESS);
            assertThat(issue.field()).isEqualTo(StageFields.DELAY_MIN_MS);
            assertThat(issue.message()).contains("no effect", "clocks", "server-side storage", "more than 5 seconds");
        });
    }

    @Test
    void whenIdentifierPolicyHasNoLookup_thenItIsRejected() {
        FlowGraph graph = withLookup(null);

        assertThat(codes(graph)).containsExactly(IssueCode.REQUIRED);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"payment\": []}",
                "{\"\": [request.path]}",
                "{\"payment\": [request.path], \"payment\": [request.method]}"
            })
    void whenGroupsAreMalformed_thenExpressionIsRejected(String lookup) {
        assertThat(codes(withLookup(lookup))).contains(IssueCode.INVALID_EXPRESSION);
    }

    @Test
    void whenDraftIsIncomplete_thenOnlyStorableFieldsAreRequired() {
        FlowGraph graph = withStage(valid, CREATE, stage -> withIdentifier(withStorage(stage, null, null), null));

        assertThat(DraftValidator.validate(graph, ALL_ACTIVE).errors()).isEmpty();
    }

    @Test
    void whenDraftStageHasNoNameOrKnownService_thenDraftIsRejected() {
        FlowGraph graph = withStage(valid, CREATE, stage -> withName(stage, " "));

        assertThat(DraftValidator.validate(graph, new ServiceAvailability(Set.of(), Set.of(), Set.of()))
                        .errors())
                .extracting(ValidationIssue::code)
                .contains(IssueCode.REQUIRED, IssueCode.UNKNOWN_SERVICE);
    }

    private FlowGraph withMatcher(String matcher) {
        return withStage(
                valid,
                CREATE,
                stage -> withIdentifier(stage, new IdentifierSpec(matcher, ResolutionPolicy.INITIALIZE, null, null)));
    }

    private static List<Tuple> warnings(FlowGraph graph) {
        ValidationReport report = validate(graph);
        assertThat(report.errors()).isEmpty();
        return report.warnings().stream()
                .map(issue -> tuple(issue.stageKey(), issue.code()))
                .toList();
    }

    private FlowGraph withDelays(long minimum, Long maximum) {
        return withStage(
                withStage(valid, INITIATE, stage -> withStorage(stage, StoragePolicy.SERVER, Limits.RUN_MS)),
                PROCESS,
                stage -> withValidator(stage, new ValidatorSpec(minimum, maximum, 1, 1, null, null)));
    }

    private FlowGraph withLookup(String lookup) {
        return withStage(
                valid,
                VERIFY,
                stage -> withIdentifier(
                        stage,
                        new IdentifierSpec("request.path == \"/x\"", ResolutionPolicy.IDENTIFIER_ONLY, lookup, null)));
    }

    private static ValidationReport validate(FlowGraph graph) {
        return Wording.check(FlowValidator.validate(graph, ALL_ACTIVE));
    }

    private static List<String> messages(FlowGraph graph) {
        return validate(graph).errors().stream().map(ValidationIssue::message).toList();
    }

    private static List<IssueCode> codes(FlowGraph graph) {
        return validate(graph).errors().stream().map(ValidationIssue::code).toList();
    }
}
