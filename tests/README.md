# Assessment verification

The expected outcomes in held-out.json were assigned by reading synthetic scenarios, before executing the classifier. Labels are independent of program output. The same development author (Codex) supplied labels and code. This small, transparent corpus measures illustrative behavior and supplies no independent human adjudication. Keep this set frozen when changing rules. Use fresh independently reviewed cases for subsequent validation.

Run the Maven test suite from the repository root. The tests/ directory also provides the runnable HTTP smoke suite. The Java tests in src/test cover policy behavior, bounded input, persistence and concurrent replay. The benchmark evaluates every held-out row, including errors in classification. A held-out discrepancy is a measurement, not permission to relabel a case.

The reviewer added 16 synthetic, pre-labeled cases in reviewer-cases.json, including benign unfamiliar phrases, role changes and indirect speech. The benchmark scores this set separately. Both corpora are author-labeled. The new regression tests also exercise a whole 128-turn call, catalog precedence, public evidence attribution and a caller transaction rollback.

After Maven packaging, run `python tests/check_bundle.py` to check every bundled dependency against the packaged application.

