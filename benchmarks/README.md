# Reproduce the measurements

Build from the repository root and use Java 21. Each execution starts with a fresh H2 in-memory database. The dashboard reads the results file on demand.

```sh
java -Xms128m -Xmx512m -jar target/voiceguard-1.0.0.jar --spring.main.web-application-type=none --spring.datasource.url=jdbc:h2:mem:benchmark --voiceguard.experiment=true
```

The engine cycles through the frozen 24-case synthetic corpus. It warms up with 3,000 calls, then runs three paired trials per size with alternating worker order. Each arm processes the same input order. A wave contains up to 32 submitted futures. Per-call latency includes time waiting within a wave. Throughput uses total wall time including pool creation, admission and completion. Latency percentiles use nearest rank. Java verifies result invariants inside each audit. The driver counts rejected invariants and processing exceptions. Heap after a run is a noisy JVM snapshot, not peak RSS. It includes allocations awaiting garbage collection. Timing samples occupy eight bytes per call plus array overhead.

The persisted-service arm adds fingerprinting, locking, serialization, Hibernate and a real H2 transaction per call with unique IDs. It warms 100 writes and measures 100 and 1,000 writes in single trials, one and four workers. It excludes HTTP, browser rendering, disk I/O and network transit. Later arms share the growing database. Use the separate HTTP smoke benchmark for the loopback boundary.

Quality scoring uses confirmed FAIL as the positive class. A REVIEW on a labeled violation counts as a miss. PASS and REVIEW are distinct for three-way exact agreement. The critical metric requires a CRITICAL finding on a case labeled critical. Results include every prediction for inspection.

Run on an idle machine for performance comparisons. CPU clock, thermals, host contention, fixture reuse, JVM warm-up, ordering and storage all affect these measurements. No production calls, audio or annotated field data were available.

The recorded machine was a Ryzen 5 3500U on Windows 11 with eight logical processors. Some engine trials overlapped other local verification work. The loopback experiment used Temurin 21.0.8, a 128–512 MiB heap and a local H2 file. It sent 20 warm-up calls followed by 100 unique HTTP POSTs with one client, then 100 with four clients. Its latency clock starts immediately before each synchronous request. The fixture cycle contains the three development samples. HTTP samples use the Python standard library, which includes connection setup and client-side JSON work in the measured boundary.

