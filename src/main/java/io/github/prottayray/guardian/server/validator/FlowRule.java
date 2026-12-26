package io.github.prottayray.guardian.server.validator;

// Rules only run on graphs that passed DraftValidator, so the fields it requires are present.
@FunctionalInterface
interface FlowRule {

    void check(FlowValidationContext context, IssueCollector issues);

    /*
     * Whether a version that was finalized earlier has to follow this rule when somebody publishes it. That is rarely
     * right: such a version worked, and a new rule must not stop people from going back to it. Only what would do harm
     * now, whatever was true when the version was finalized, counts again.
     */
    default boolean countsForFinalizedVersions() {
        return false;
    }
}
