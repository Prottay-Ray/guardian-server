package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import java.util.List;

// Full validation for finalization, and the part of it that counts again for publication.
public final class FlowValidator {

    private static final List<FlowRule> RULES = List.of(
            new StructureRule(),
            new ServiceStatusRule(),
            new ProjectServiceRule(),
            new StorageRule(),
            new CookieAfterLookupRule(),
            new ClientStorageRule(),
            new StartStorageRule(),
            new RepetitionRule(),
            new IdentifierRule(),
            new ExpressionRule(),
            new TimingRule(),
            new ContextRule(),
            new LookupRule(),
            new BroadMatcherRule(),
            new DuplicateMatcherRule(),
            new UniqueNameRule());

    private FlowValidator() {}

    public static ValidationReport validate(FlowGraph graph, ServiceAvailability services) {
        ValidationReport draftReport = DraftValidator.validate(graph, services);
        return draftReport.isValid() ? validate(graph, services, RULES) : draftReport;
    }

    // Before a finalized version is published. It was checked completely when it was finalized.
    public static ValidationReport validateFinalized(FlowGraph graph, ServiceAvailability services) {
        return validate(
                graph,
                services,
                RULES.stream().filter(FlowRule::countsForFinalizedVersions).toList());
    }

    // The names of the stages alone, for what needs nothing else.
    public static List<ValidationIssue> findEqualNames(FlowGraph graph) {
        IssueCollector issues = new IssueCollector();
        UniqueNameRule.check(graph.stages(), issues);
        return issues.toReport().errors();
    }

    private static ValidationReport validate(FlowGraph graph, ServiceAvailability services, List<FlowRule> rules) {
        FlowValidationContext context = new FlowValidationContext(graph, services);
        IssueCollector issues = new IssueCollector();
        rules.forEach(rule -> rule.check(context, issues));
        return issues.toReport();
    }
}
