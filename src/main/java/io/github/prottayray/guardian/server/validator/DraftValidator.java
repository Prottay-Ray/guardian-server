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
                    "The name has more than " + Limits.NAME_LENGTH + " characters");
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
                    "The service does not exist. Choose another one");
        }
    }

    private static void checkContext(StageNode stage, IssueCollector issues) {
        if (stage.ttlMs() != null && stage.ttlMs() <= 0) {
            issues.error(
                    IssueCode.INVALID_VALUE,
                    stage,
                    StageFields.TTL_MS,
                    "The run has to be kept for some time. Set more than 0 milliseconds");
        }
        if (stage.contextWhitelist() != null
                && stage.contextWhitelist().stream().anyMatch(DraftValidator::isBlank)) {
            issues.error(
                    IssueCode.INVALID_VALUE,
                    stage,
                    StageFields.CONTEXT_WHITELIST,
                    "The context to keep has an entry without a name. Remove it, or enter the name of a value in the "
                            + "context");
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
                    "Say which requests are this stage, such as "
                            + "request.method == \"POST\" && request.path == \"/payments\"");
        }
        if (policy == null) {
            issues.error(
                    IssueCode.REQUIRED,
                    stage,
                    StageFields.RESOLUTION_POLICY,
                    "Choose how a request finds its run. The first stage starts a new run. For the others, the run "
                            + "is sent by the client or found by lookup");
        } else if (identifier.lookupParams() != null && !policy.usesLookup()) {
            issues.error(
                    IssueCode.INVALID_RESOLUTION,
                    stage,
                    StageFields.LOOKUP_PARAMS,
                    "This stage does not find its run by lookup. Remove the values to look it up by, or "
                            + "choose to find the run by lookup");
        }
    }

    private static void checkDelays(StageNode stage, IssueCollector issues) {
        ValidatorSpec validator = stage.validator();
        if (validator.delayMinMs() < 0) {
            issues.error(
                    IssueCode.INVALID_TIMING, stage, StageFields.DELAY_MIN_MS, "The earliest time cannot be negative");
        }
        if (validator.delayMaxMs() != null && validator.delayMaxMs() < validator.delayMinMs()) {
            issues.error(
                    IssueCode.INVALID_TIMING,
                    stage,
                    StageFields.DELAY_MAX_MS,
                    "The latest time is before the earliest one. Change one of them");
        }
    }

    private static void checkRepetitions(StageNode stage, IssueCollector issues) {
        ValidatorSpec validator = stage.validator();
        if (validator.repeatMin() < 1) {
            issues.error(
                    IssueCode.INVALID_REPETITION, stage, StageFields.REPEAT_MIN, "\"At least\" has to be 1 or more");
        }
        if (validator.repeatMax() != null && validator.repeatMax() < validator.repeatMin()) {
            issues.error(
                    IssueCode.INVALID_REPETITION,
                    stage,
                    StageFields.REPEAT_MAX,
                    "\"At most\" is lower than \"At least\". Change one of them");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
