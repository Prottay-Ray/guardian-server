package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import java.util.List;
import java.util.stream.Stream;

// Full validation for finalization and publication.
public final class FlowValidator {

    private static final List<FlowRule> RULES = List.of(
            new StructureRule(),
            new ServiceStatusRule(),
            new ProjectServiceRule(),
            new StorageRule(),
            new ClientStorageRule(),
            new StartStorageRule(),
            new RepetitionRule(),
            new IdentifierRule(),
            new ExpressionRule(),
            new TimingRule(),
            new ContextRule(),
            new LookupRule(),
            new BroadMatcherRule(),
            new DuplicateMatcherRule());

    // A version that was finalized before one of these rules still works, so it can still be published.
    private static final List<FlowRule> RULES_FOR_NEW_VERSIONS = List.of(new UniqueNameRule());

    private FlowValidator() {}

    public static ValidationReport validate(FlowGraph graph, ServiceAvailability services) {
        return validate(
                graph,
                services,
                Stream.concat(RULES.stream(), RULES_FOR_NEW_VERSIONS.stream()).toList());
    }

    public static ValidationReport validateFinalized(FlowGraph graph, ServiceAvailability services) {
        return validate(graph, services, RULES);
    }

    // The names of the stages alone, for what needs nothing else.
    public static List<ValidationIssue> findEqualNames(FlowGraph graph) {
        IssueCollector issues = new IssueCollector();
        UniqueNameRule.check(graph.stages(), issues);
        return issues.toReport().errors();
    }

    private static ValidationReport validate(FlowGraph graph, ServiceAvailability services, List<FlowRule> rules) {
        ValidationReport draftReport = DraftValidator.validate(graph, services);
        if (!draftReport.isValid()) {
            return draftReport;
        }
        FlowValidationContext context = new FlowValidationContext(graph, services);
        IssueCollector issues = new IssueCollector();
        rules.forEach(rule -> rule.check(context, issues));
        return issues.toReport();
    }
}
