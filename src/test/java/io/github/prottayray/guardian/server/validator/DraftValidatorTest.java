package io.github.prottayray.guardian.server.validator;

import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.withIdentifier;
import static io.github.prottayray.guardian.server.support.BookingFlow.withName;
import static io.github.prottayray.guardian.server.support.BookingFlow.withService;
import static io.github.prottayray.guardian.server.support.BookingFlow.withStage;
import static io.github.prottayray.guardian.server.support.BookingFlow.withStorage;
import static io.github.prottayray.guardian.server.support.BookingFlow.withValidator;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.Wording;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DraftValidatorTest {

    private static final long SERVICE = 1;
    private static final ServiceAvailability SERVICES =
            new ServiceAvailability(Set.of(SERVICE), Set.of(SERVICE), Set.of(SERVICE));

    @Test
    void whenNameIsTooLong_thenDraftIsRejected() {
        assertRejected(stage -> withName(stage, "x".repeat(129)), IssueCode.INVALID_VALUE, "name");
    }

    @Test
    void whenTtlIsNotPositive_thenDraftIsRejected() {
        assertRejected(stage -> withStorage(stage, StoragePolicy.CLIENT, 0L), IssueCode.INVALID_VALUE, "ttlMs");
    }

    @Test
    void whenServiceIsMissing_thenDraftIsRejected() {
        assertRejected(stage -> withService(stage, null), IssueCode.REQUIRED, "serviceId");
    }

    @Test
    void whenContextKeyHasNoName_thenDraftIsRejected() {
        assertRejected(stage -> withContextKeys(stage, List.of("id", " ")), IssueCode.INVALID_VALUE, "contextKeys");
    }

    @Test
    void whenIdentifierHasNoMatcher_thenDraftIsRejected() {
        IdentifierSpec identifier = new IdentifierSpec(" ", ResolutionPolicy.INITIALIZE, null, null);

        assertRejected(stage -> withIdentifier(stage, identifier), IssueCode.REQUIRED, "identifier.requestMatcher");
    }

    @Test
    void whenIdentifierHasNoResolutionPolicy_thenDraftIsRejected() {
        IdentifierSpec identifier = new IdentifierSpec("true", null, null, null);

        assertRejected(stage -> withIdentifier(stage, identifier), IssueCode.REQUIRED, "identifier.resolutionPolicy");
    }

    @Test
    void whenPolicyIgnoresLookup_thenLookupParametersAreRejected() {
        IdentifierSpec identifier =
                new IdentifierSpec("true", ResolutionPolicy.COOKIE_ONLY, "{\"a\": [request.path]}", null);

        assertRejected(
                stage -> withIdentifier(stage, identifier), IssueCode.INVALID_RESOLUTION, "identifier.lookupParams");
    }

    @ParameterizedTest
    @CsvSource({"-1, , delayMinMs", "10, 5, delayMaxMs"})
    void whenDelaysAreInconsistent_thenDraftIsRejected(Long delayMin, Long delayMax, String field) {
        ValidatorSpec validator = new ValidatorSpec(delayMin, delayMax, 1, 1, null, null);

        assertRejected(stage -> withValidator(stage, validator), IssueCode.INVALID_TIMING, "validator." + field);
    }

    @ParameterizedTest
    @CsvSource({"0, 1, repeatMin", "3, 2, repeatMax"})
    void whenRepetitionsAreInconsistent_thenDraftIsRejected(Integer repeatMin, Integer repeatMax, String field) {
        ValidatorSpec validator = new ValidatorSpec(0L, null, repeatMin, repeatMax, null, null);

        assertRejected(stage -> withValidator(stage, validator), IssueCode.INVALID_REPETITION, "validator." + field);
    }

    private static StageNode withContextKeys(StageNode stage, List<String> contextKeys) {
        return new StageNode(
                stage.stageKey(),
                stage.serviceId(),
                stage.name(),
                stage.storagePolicy(),
                stage.ttlMs(),
                contextKeys,
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                stage.validator());
    }

    private static void assertRejected(UnaryOperator<StageNode> change, IssueCode code, String field) {
        FlowGraph graph = withStage(BookingFlow.graph(SERVICE), CREATE, change);

        List<ValidationIssue> errors =
                Wording.check(DraftValidator.validate(graph, SERVICES)).errors();

        assertThat(errors).singleElement().satisfies(issue -> {
            assertThat(issue.code()).isEqualTo(code);
            assertThat(issue.field()).isEqualTo(field);
            assertThat(issue.stageKey()).isEqualTo(CREATE);
        });
    }
}
