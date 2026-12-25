package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.model.ValidatorSpec;

/*
 * Checks only what the database needs to store a draft.
 * Incomplete graphs are allowed until finalization.
 */
public final class DraftValidator {

    private DraftValidator() {}

    public static ValidationReport validate(FlowGraph graph, ServiceAvailability services) {
        IssueCollector issues = new IssueCollector();
        for (StageNode stage : graph.stages()) {
            checkName(stage, issues);
            checkService(stage, services, issues);
            checkContext(stage, issues);
            if (stage.identifier() != null) {
                checkIdentifier(stage, issues);
            }
            if (stage.validator() != null) {
                checkDelays(stage, issues);
                checkRepetitions(stage, issues);
            }
        }
        return issues.toReport();
    }

    private static void checkName(StageNode stage, IssueCollector issues) {
        if (stage.name() == null || stage.name().isBlank()) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.NAME, "A stage name is required");
        } else if (stage.name().length() > Limits.NAME_LENGTH) {
            issues.error(
                    IssueCode.INVALID_VALUE,
                    stage,
                    StageFields.NAME,
                    "The name exceeds " + Limits.NAME_LENGTH + " characters");
        }
    }

    private static void checkService(StageNode stage, ServiceAvailability services, IssueCollector issues) {
        if (stage.serviceId() == null) {
            issues.error(IssueCode.REQUIRED, stage, StageFields.SERVICE_ID, "A service is required");
        } else if (!services.isKnown(stage.serviceId())) {
            issues.error(
                    IssueCode.UNKNOWN_SERVICE,
                    stage,
                    StageFields.SERVICE_ID,
                    "The service does not exist. Use the ID of an existing one");
        }
    }

    private static void checkContext(StageNode stage, IssueCollector issues) {
        if (stage.ttlMs() != null && stage.ttlMs() <= 0) {
            issues.error(IssueCode.INVALID_VALUE, stage, StageFields.TTL_MS, "The TTL must be above 0 milliseconds");
        }
        if (stage.contextWhitelist() != null
                && stage.contextWhitelist().stream().anyMatch(DraftValidator::isBlank)) {
            issues.error(
                    IssueCode.INVALID_VALUE,
                    stage,
                    StageFields.CONTEXT_WHITELIST,
                    "The whitelist has an empty entry. Remove it, or use the name of a context value");
        }
    }

    private static void checkIdentifier(StageNode stage, IssueCollector issues) {
        IdentifierSpec identifier = stage.identifier();
        ResolutionPolicy policy = identifier.resolutionPolicy();
        if (identifier.requestMatcher() == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.REQUEST_MATCHER,
                    "A stage identifier needs an expression that says which requests are this stage, such as "
                            + "request.method == \"POST\" && request.path == \"/payments\"");
        }
        if (policy == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.RESOLUTION_POLICY,
                    "A stage identifier needs a resolution policy. Use INITIALIZE for the start stage, and COOKIE_ONLY, "
                            + "IDENTIFIER_ONLY or COOKIE_OR_IDENTIFIER for the others");
        } else if (identifier.lookupParams() != null && !policy.usesLookup()) {
            issues.error(
                    IssueCode.INVALID_RESOLUTION,
                    stage,
                    StageFields.LOOKUP_PARAMS,
                    policy + " does not use lookup parameters. Remove them, or use IDENTIFIER_ONLY or "
                            + "COOKIE_OR_IDENTIFIER");
        }
    }

    private static void checkDelays(StageNode stage, IssueCollector issues) {
        ValidatorSpec validator = stage.validator();
        if (validator.delayMinMs() < 0) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MIN_MS,
                    "The minimum delay must not be negative");
        }
        if (validator.delayMaxMs() != null && validator.delayMaxMs() < validator.delayMinMs()) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MAX_MS,
                    "The maximum delay is below the minimum delay. Raise delayMaxMs or lower delayMinMs");
        }
    }

    private static void checkRepetitions(StageNode stage, IssueCollector issues) {
        ValidatorSpec validator = stage.validator();
        if (validator.repeatMin() < 1) {
            issues.error(
                    IssueCode.INVALID_REPETITION,
                    stage,
                    StageFields.REPEAT_MIN,
                    "The minimum repetition must be at least 1");
        }
        if (validator.repeatMax() != null && validator.repeatMax() < validator.repeatMin()) {
            issues.error(
                    IssueCode.INVALID_REPETITION,
                    stage,
                    StageFields.REPEAT_MAX,
                    "The stage has to happen more often than it may. Raise repeatMax or lower repeatMin");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
