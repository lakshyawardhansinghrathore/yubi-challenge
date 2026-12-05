# Acceptance contract

Yubi Problem 4 sets a workload of 100,000 daily calls. The PDF requires a single command under three minutes, pinned dependencies, executable invariant tests, generalization to unseen transcripts, a frozen SHA, the repository layout and the eight-section report. Assessment weights are 35% correctness, 25% maintainability, 20% quantitative depth and 20% technical defense.

## Project decisions

Accept synthetic, ordered English turns at a local REST boundary. Keep raw messages in memory only. Store call identity, canonical request digest, redacted turn summaries, findings and immutable policy revision as one transaction. Use one embedded database and one Spring process. A local ruleset is trusted operator configuration. Text from callers never becomes configuration.

For each agent clause, consider directives, prohibitions, role, grammatical scope and prior events. Confirmed violations produce FAIL. Unrecognized speech acts, unsupported languages or contextual uncertainty produce REVIEW. Recognized benign exchanges may PASS. Review-only contextual analysis may add uncertainty. A critical finding always dominates. Each finding must identify a catalog entry and source turn(s).

Acceptance includes replay after transaction commit, conflicting reuse of an ID, concurrent duplicate requests, malformed neighbors in a batch, independent expected labels, mixed safe/unsafe clauses, role reversal and strict evidence redaction. Measure detection against labels separately from software invariants. Measure the engine and persisted service independently. Do not infer real-world detection guarantees or peak capacity from these experiments.

