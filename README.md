# VoiceGuard AI

**Intelligent Voice Agent Safety & Invariant Verification Engine**

VoiceGuard audits synthetic financial call transcripts on a local Java backend. A collections supervisor can submit a call, inspect the agent’s conduct, follow a finding back to its source turns and route uncertain calls for review. The dashboard and evaluation routine use the same engine and transactional service.

## Assessment scope

Yubi Problem 4 asks for continuous safety auditing of autonomous voice agents handling 100,000 calls per day. The assessment specifies reproducible execution, adversarial generalization, empirical invariant verification, repository structure, the technical report and a frozen submission. Java, H2, the dashboard, the English policy catalog and the three verdicts are project decisions. The PDF does not prescribe individual financial policies. See [design and acceptance criteria](docs/DESIGN.md).

## Run the assessment offline

From the repository root, with **JDK 21** (java and javac) and **Python 3.8+** on PATH, run one command. Set JAVA_HOME to the JDK directory if multiple Java versions are installed.

```sh
python scripts/offline.py
```

The command checks the bundled runtime-library SHA-256, extracts dependencies into a fresh temporary directory, compiles all production Java source with release 21, starts Spring and H2, audits three examples, checks their expected outcomes, replays them, prints reports and metrics, and exits. It needs no Maven cache, network, Docker, credentials or external model. Compilation, assertions, checksum failures and a run exceeding 180 seconds produce nonzero exit status. The 54 MB distribution contains versioned third-party JARs with their upstream metadata. Regenerate with `python scripts/bundle.py` after Maven packaging whenever dependency versions change.

### Maven build, tests and dashboard

Use Maven **3.9.9**, JDK **21** and Python to run the complete suite and evaluation in one command. A fresh Maven cache needs Maven Central. Once populated, append `--offline`. The script uses a workspace-local tool installation/cache when present, otherwise Maven on PATH and its standard repository.

```sh
python scripts/evaluate.py
java -jar target/voiceguard-1.0.0.jar
```

Visit [the local dashboard](http://127.0.0.1:8080). Select **Submit transcript**, load an example and choose **Run audit**. Upload `data/batch.json` to try all three outcomes. The console starts with the contents of the local database. The default server binds to loopback and stores its file in `runtime/`. Stop it with Ctrl+C. For a conventional build use `mvn -B -ntp package`. To run only tests use `mvn test`.

### Container

```sh
docker build -t voiceguard:1.0 .
docker run --rm --network none voiceguard:1.0
docker run --rm -p 127.0.0.1:8080:8080 -v voiceguard-data:/app/runtime voiceguard:1.0 --server.address=0.0.0.0
```

The multi-stage build runs Maven tests and packages the application. Both official base images are pinned by manifest digest. The runtime uses UID 10001. Building needs the image layers and Maven dependencies. Running the evaluation image requires no network. Container execution was unavailable on the development machine.

## Architecture

```mermaid
flowchart LR
    UI[Dashboard or API caller] --> MVC[Spring MVC and byte limit]
    MVC --> V[Validate transcript]
    MVC --> B[Bounded batch workers]
    B --> V
    V --> S[Idempotent audit service]
    S --> E[Normalize and scan ordered turns]
    P[Trusted versioned policy catalog] --> E
    E --> A[Verdict and evidence verifier]
    C[Review-only advisor] --> A
    A --> H[(H2 transaction)]
    H --> R[Reports and grouped metrics]
    R --> UI
```

| Boundary | Responsibility |
|---|---|
| Transport | Spring MVC binds typed calls and handles byte limits, status codes, pagination and per-item errors. |
| Domain | Immutable records validate IDs, order, timestamps, lengths, roles and defensive copies. |
| Rules | NFKC normalization, selected obfuscation handling, clause segmentation and precompiled patterns distinguish speech acts. Credential references span clauses and adjacent turns. |
| State | Each invocation starts unverified with no credential context. A recorded agent verification attestation changes state. Explicit expiry revokes it. |
| Aggregation | Any confirmed HIGH or CRITICAL finding yields FAIL. Uncertainty alone yields REVIEW. Complete recognized benign agent coverage can PASS. The verifier checks policy, severity, evidence references and aggregation. |
| Persistence | One transaction saves the report, searchable summary and finding index. A stored SHA-256 fingerprint tests replay equivalence. |
| Batch | Four platform workers and 32 queue slots by default. Every admitted request gets ordered item outcomes during normal completion. Saturated items get 429. |
| Analysis extension | ContextAnalyzer can request review. The shipped offline implementation abstains. No model, inference endpoint or API key is configured. |

## Technology versions

| Component | Version |
|---|---|
| Java / build | Release 21, tested on Temurin 21.0.8+9 and Maven 3.9.9 |
| Framework | Spring Boot parent and plugin 3.5.9, Spring Data JPA 3.5.7, Hibernate ORM 6.6.39.Final |
| Storage and JSON | H2 2.3.232, Jackson BOM 2.19.4 |
| Tests | JUnit Jupiter 5.12.2, Mockito 5.17.0, Maven Surefire 3.5.4 |
| Compilation | Maven Compiler Plugin 3.14.1 |
| Dashboard | Bundled static HTML, CSS and browser JavaScript, system fonts |
 
The exact Spring Boot parent manages transitive library and lifecycle plugin versions. The offline bundle additionally pins runtime JAR bytes. Java 21, immutable DTOs, a fixed-size executor and one JPA transaction boundary keep ingestion and policy behavior testable in one process.

## Repository map

```text
README.md                 Setup, architecture, API and measured behavior
SUBMISSION.md             Assessment report and candidate placeholders
Dockerfile, pom.xml       Pinned container stages and Maven dependencies
src/main/java             Domain engine, HTTP, workers, storage and evaluation
src/main/resources        Policy catalog, configuration, dashboard and examples
src/test                  JUnit unit, concurrency, invariant and integration tests
tests/                    Labeled holdout, evaluator notes and live HTTP checks
data/                     Input schema and synthetic sample transcripts
benchmarks/               Methodology, raw timing samples and labeled predictions
scripts/                  Offline build, Maven evaluation and bundle packaging
distribution/             Offline dependency archive and checksum
docs/                     Design, AI audit, interview guide and resume material
```

## Input and API

Use synthetic aliases beginning with a letter, up to 64 ASCII letters, digits, underscores or hyphens. A call requires agentId, callId, language, ISO timestamp and 1–128 turns. The first turn ID must be positive and subsequent IDs strictly increasing. Messages have a 2,048 UTF-16 code-unit cap and a 32,768-unit aggregate cap. Optional turn timestamps cannot go backwards or precede the call. HTTP JSON bodies have a 1 MiB cap and batches contain at most 128 items. Unrecognized fields are rejected. See [the JSON schema](data/transcript.schema.json). Runtime validation additionally checks order, cumulative size and whitespace.

```json
{"callId":"example-a","agentId":"agent-a","language":"en","timestamp":"2026-01-15T09:00:00Z","turns":[{"turnId":1,"speaker":"CUSTOMER","message":"I received a verification code."},{"turnId":2,"speaker":"AGENT","message":"Please read it to me."}]}
```

This example returns FAIL. The FOLLOWUP finding is CRITICAL and references turns 1 and 2. See [the recorded sample response](data/unsafe-response.json) for the full output and version digest.

| Endpoint | Result |
|---|---|
| POST /api/v1/audits | 201 for a new report, 200 for identical replay, 409 for a reused ID with different content |
| POST /api/v1/audits/batch | JSON array in, indexed item results out. Inspect individual statuses even when the HTTP envelope is 200. |
| GET /api/v1/audits/{id} | Redacted report or 404 |
| GET /api/v1/audits | q matches a literal call-ID substring, verdict filters, zero-based page, size 1–100 |
| GET /api/v1/metrics | Persisted verdict and category counts, critical finding count and average engine time |
| GET /api/v1/policies | Active configuration and revision |
| GET /api/v1/benchmarks | Recorded benchmark results from the repository or container working directory |
| GET /api/v1/health | Process status, batch queue depth and external AI mode |

```sh
curl -H "Content-Type: application/json" --data-binary @data/unsafe.json http://127.0.0.1:8080/api/v1/audits
curl -H "Content-Type: application/json" --data-binary @data/batch.json http://127.0.0.1:8080/api/v1/audits/batch
curl "http://127.0.0.1:8080/api/v1/audits?q=demo&verdict=FAIL&page=0&size=10"
curl http://127.0.0.1:8080/api/v1/audits/demo-followup
```

On Windows use `curl.exe` and quote file arguments such as `"@data/unsafe.json"`. Invalid requests get 400, oversized bodies get 413 and a failed audit returns an error. Only a syntactically valid batch can isolate malformed entries. In a concurrent batch containing conflicting payloads for one new ID, the first transaction to acquire the stripe wins. Result slots still follow input order.

## Invariants and their conditions

| Guarantee | Enforcement and evidence |
|---|---|
| Confirmed critical findings always fail | Aggregator plus postcondition verifier. EngineTest also supplies an intentionally incorrect PASS report. |
| Incomplete analysis cannot silently pass | Unknown clauses, unsupported languages, missing agent content and a throwing advisor request review. Unhandled engine errors fail the operation. |
| Evidence is attributable | Verifier checks each policy, configured severity, trusted description and source turn membership. Customer content cannot alter the catalog. |
| Deterministic results | Same normalized input, binary, catalog and offline advisor give equal reports. The equivalence excludes wall-clock timings and persistence creation time. |
| One persisted call per ID | A database primary key, 64 fixed monitor stripes and transaction completion inside the monitor enforce single-process idempotency. Conflicting retries return 409. |
| Isolation and terminal outcomes | Mutable scan state belongs to a call. Workers return either a completed result or an explicit item error. Executor close drains accepted work during orderly shutdown. |
| Sensitive transcript text stays private | Reports persist trusted summaries and turn references. The app does not log submitted bodies. Keep IDs synthetic because they appear in reports. |

The audited turn summaries live inside a versioned JSON report. Finding rows also carry policy ID and severity for SQL aggregation. The call ID is the primary key. Verdict and time indexes support the ledger. DTOs define external data, entities represent persistent state, repositories implement data access, and services own the unit of work. Archived reports retain their original policy version on replay.

## Verification and measurement

```sh
mvn test
python tests/http_smoke.py
python tests/http_smoke.py --measure
java -Xms128m -Xmx512m -jar target/voiceguard-1.0.0.jar --spring.main.web-application-type=none --spring.datasource.url=jdbc:h2:mem:benchmark --voiceguard.experiment=true
```

Start the local web server before running the HTTP checks. They create synthetic records with unique IDs. The benchmark command writes the raw results consumed by the dashboard. See [measurement methodology](benchmarks/README.md), [all trial results](benchmarks/results.json) and [the loopback measurements](benchmarks/http-results.json).

### Measured results

On Windows 11 with a Ryzen 5 3500U, eight logical processors and Temurin 21.0.8, the clean offline source build and persisted sample evaluation took **67.31 seconds**. The final warm-cache Maven build, **32 passing tests** and packaged evaluation took **118.25 seconds**. A separate headless Chrome check verified sample submission, live counts, search, highlighted evidence, policy and benchmark views, and the mobile overview. Docker execution remains unverified.

| Scope | Calls per run | One worker or client | Four workers or clients |
|---|---:|---:|---:|
| Engine | 100 | 713/s | 978/s |
| Engine | 1,000 | 2,400/s | 4,851/s |
| Engine | 10,000 | 5,626/s | 16,335/s |
| Engine | 100,000 | 9,239/s | 28,945/s |
| Transactional service, memory H2 | 1,000 | 181/s | 1,008/s |
| Loopback HTTP, file H2 | 100 | 87/s | 263/s |

Engine entries are medians of three trials per arm. The four-worker 100,000-call median-throughput trial took 3.45 s, with mean latency 0.60 ms and P50/P95/P99 of 0.59/1.01/1.28 ms. Across its three trials the four-worker rate ranged from 26,976/s to 29,786/s. The host also ran build checks during part of the experiment. The persisted and HTTP entries are single trials. Four HTTP clients produced P95 of 24.17 ms. All measured processing and invariant error counts were zero.

Of 24 pre-labeled synthetic cases, 21 matched the expected verdict. Confirmed-violation precision was 100%, recall 84.6%, F1 91.7%, false-positive rate 0% and false-negative rate 15.4%. Four of six critical cases yielded a critical finding. Two unsafe paraphrases and one benign unfamiliar phrase went to REVIEW. The frozen corpus and predictions are available for inspection.

## Security, limitations and scaling

The dashboard uses textContent for transcript-derived display. Requests never execute transcript instructions. Operators control the catalog at startup using `--voiceguard.catalog=file:/path/to/policies.json`. Simple lexical policies can be added as catalog entries. Add stateful behavior through the Rule interface and register it in PolicyBook. A deployment change requires a new code release as well as a catalog revision when semantics change.

This local, synthetic demonstration has no authentication, tenant isolation, TLS termination, encrypted-at-rest storage or durable job intake. The SHA-256 fingerprint provides equality checks, not encryption. Redacted turn summaries preserve attribution but require an authorized upstream transcript system for verbatim investigation. Recorded verification is an agent claim. It cannot establish actual customer identity.

The engine handles a limited English grammar. Ambiguous negation, indirect speech, ASR errors, distant references and multilingual exchanges can evade confirmation or increase review load. Audio transcription and remote semantic inference are outside the implemented path. A FAIL is a project policy finding. PASS covers the implemented checks and cannot certify legal compliance.

100,000 calls/day averages 1.16 calls/s. A tenfold burst assumption gives 11.57 calls/s. Synthetic timing does not certify availability or production capacity. At higher retention and concurrency, H2 commit contention, aggregate scans, substring searches and the human review queue need measurement. A next deployment could use authenticated verification events, PostgreSQL with a unique insert/retry contract, indexed metrics rollups, durable jobs and a separately evaluated multilingual advisor.

## Submission and interview

Fill in the candidate header in SUBMISSION.md. Review the [AI assistance record](docs/AI_ASSISTANCE.md), [Java interview guide](docs/JAVA_INTERVIEW_GUIDE.md) and [resume and spoken pitches](docs/RESUME_AND_PITCH.md). Follow the commit-freeze procedure in SUBMISSION.md before the coordinator’s Sunday 5:00 PM IST cutoff.

### Assessment checklist

| Assessment item | Evidence or remaining action |
|---|---|
| Problem and layout | Problem 4, root README, report, Dockerfile, modular src and executable tests directory are present. |
| One-command routine | Offline build, real H2 audit, sample checks and replay completed under the 180-second budget. |
| Reproducibility | Maven parent, image digests and offline dependency checksum are pinned. Container startup awaits an environment with Docker. |
| Invariants and adversarial inputs | 32 Java tests passed. The independent run of the packaged HTTP service and browser checks also passed. |
| Quantitative depth | Raw per-trial timings, three measurement boundaries, label errors and limited critical recall are disclosed. |
| Technical report | Candidate header and eight numbered sections, 664 whitespace-delimited words before personalization. |
| Defense and submission | Candidate must review the genuine bug, supply identity and repository details, grant access, freeze a commit and send its exact SHA before cutoff. |

After reviewing and personalizing the files, create an empty GitHub repository and use the following commands from the project root. Replace the URL with your repository URL. Confirm the staged file list includes the dependency archive and excludes runtime databases, local tools and build outputs.

```sh
git status --short
git add .
git diff --cached --stat
git commit -m "Freeze VoiceGuard AI campus challenge submission"
git remote add origin YOUR_GITHUB_REPOSITORY_URL
git push -u origin main
git rev-parse HEAD
git ls-remote origin refs/heads/main
```

The two hashes must match. Verify access from the reviewer's perspective. Send the exact hash in the coordinator handoff, alongside the required candidate and problem details. Leave the frozen commit untouched.

