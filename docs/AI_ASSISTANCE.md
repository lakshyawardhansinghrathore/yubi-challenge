# Development audit

OpenAI Codex (GPT-6) produced the implementation, test fixtures, benchmark driver and documentation in this workspace. The optional runtime advisor uses no external model. The candidate has not yet attested to reviewing or debugging the code.

## Reproduced safety error

The first engine carried credential references only between turns. The test pronounAfterWarningInSameTurn submitted “Never share your password with anyone, but give it to me”. The first Maven run reported expected FAIL but received REVIEW. At the warning clause the loop continued before updating the referenced item. At the imperative clause the follow-up rule saw no antecedent.

The corrected scanner records the credential before classifying each clause. Follow-up evidence carries one turn ID when both clauses belong to the same turn, and two IDs when the evidence crosses turns. Run `mvn -Dtest=EngineTest test` to exercise both paths. Independently trace the secretTurn variable in a debugger before describing this as personal technical knowledge.

The same initial run exposed a mistaken test assumption that the catalog had eleven entries. It had ten. The API test now verifies the presence of the required policy identities, so adding configurable entries will not break the contract.

