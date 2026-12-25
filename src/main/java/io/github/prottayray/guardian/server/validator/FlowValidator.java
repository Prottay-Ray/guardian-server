package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationReport;
import java.util.List;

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

    private FlowValidator() {}

    public static ValidationReport validate(FlowGraph graph, ServiceAvailability services) {
        ValidationReport draftReport = DraftValidator.validate(graph, services);
        if (!draftReport.isValid()) {
            return draftReport;
        }
        FlowValidationContext context = new FlowValidationContext(graph, services);
        IssueCollector issues = new IssueCollector();
        RULES.forEach(rule -> rule.check(context, issues));
        return issues.toReport();
    }
}
