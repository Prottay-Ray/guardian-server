package io.github.prottayray.guardian.server.validator;

// Rules only run on graphs that passed DraftValidator, so the fields it requires are present.
@FunctionalInterface
interface FlowRule {

    void check(FlowValidationContext context, IssueCollector issues);
}
