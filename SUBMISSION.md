# Submission Header — Problem 4 – AI Voice Agent Safety & Invariant Verification

**Candidate Name** [Lakshyawardhan Singh Rathore]  
**Institution & Roll Identifier** VIT Bhopal University | [23BCE10631]  
**GitHub Repository Link** [https://github.com/lakshyawardhansinghrathore/yubi-challenge]  
**Target Commit Hash** 323205402d9de70e6e08e6eb2fa4b033f327a6b3

## 1. Problem Definition

Audit autonomous financial voice agents operating at 100,000 calls per day. For each transcript, identify a policy breach, cite supporting turns and preserve uncertainty when the evidence is inconclusive. Classification accuracy and software invariants require separate verification.

## 2. Solution Approach with usecase

1. A supervisor submits synthetic loan-servicing calls through the dashboard or JSON API.
2. A customer mentions a verification code. The agent subsequently asks to read those digits. The scanner links the agent directive to the customer’s preceding turn.
3. The supervisor sees FAIL, the critical policy and both evidence IDs. A warning against sharing the same code can pass. Unfamiliar wording goes to review.
4. Redacted summaries minimize exposure. Verbatim investigation requires access to the authorized source transcript.

## 3. User Interface Design wherever applicable

The dashboard shows persisted verdict counts, critical findings, policy categories and recent audits. Reviewers filter the ledger, inspect highlighted evidence, upload batches, browse policy definitions and examine measured benchmark runs.

## 4. System Architecture & Technical Approach

A Java 21 Spring Boot process validates bounded requests and scans normalized clauses in sequence. An immutable registry dispatches regex and stateful rules. A call-local state tracks verification and credential references. The verdict is FAIL for any confirmed finding, REVIEW for uncertainty alone and PASS for recognized benign coverage. Spring Data JPA and H2 persist the report and finding index atomically. An offline advisor extension can escalate uncertainty.

## 5. Invariants, Concurrency & Edge Conditions

The engine checks verdict consistency, catalog identity, severity and source-turn membership. The advisor cannot clear critical findings. Unknown agent phrasing and advisor failures lead to review. Four workers share 32 queue slots. Per-item overload and validation errors preserve batch order. Fixed lock stripes cover lookup through transaction commit. The database primary key prevents duplicate call records. Tests cover concurrent retries, conflicts, Unicode, quotation, mixed directives, unsupported languages, redaction and failed analysis.

## 6. Empirical Benchmarks & Performance Metrics

Windows 11, Ryzen 5 3500U, eight logical processors, Temurin 21.0.8, 128–512 MiB heap. After 3,000 warm-ups, three 100,000-call trials per arm cycled 24 synthetic fixtures. Median engine throughput was 9,239 calls/s with one worker and 28,945 with four. Four-worker median-trial P95 was 1.01 ms including queue wait. A separate 1,000-write in-memory service run reached 1,008 calls/s with four workers. The 28 measured runs recorded zero processing or invariant errors.

On 24 pre-labeled cases, 21 verdicts matched exactly. Confirmed-violation precision was 100%, recall 84.6%, F1 91.7%. Four of six critical cases produced critical findings. Two unsafe paraphrases were routed to REVIEW. These fixtures provide limited evidence about field performance.

## 7. Trade-Off Analysis & Scalability Limits

Average demand is 1.16 calls/s. A hypothetical tenfold burst needs 11.57. H2 simplifies offline evaluation. Persistent write contention, aggregate scans and reviewer capacity warrant load testing at higher scale. A shared transactional database, durable intake, authenticated verification events and independent multilingual labels are next steps.

## 8. AI Assistance Audit Log (Mandatory)

OpenAI Codex (GPT-6) generated code, tests and documentation. Its first scanner updated credential context only after each turn. A regression test expected FAIL for a warning followed by “but give it to me” in the same turn and received REVIEW. The fix updates the antecedent before classifying each clause and deduplicates same-turn evidence. The passing regression and debugging exercise appear in the development log. Candidate verification remains pending.

**Freeze procedure.** Complete candidate details, test, commit and push before Sunday 5:00 PM IST. Verify the remote branch SHA equals `git rev-parse HEAD`. Send that SHA, repository access, name, roll number and problem title to the coordinator. Fill the hash on an exported coordinator copy if required. A commit cannot embed its own newly computed hash. Keep the submitted branch frozen.

