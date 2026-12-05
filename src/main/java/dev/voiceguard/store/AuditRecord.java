package dev.voiceguard.store;

import dev.voiceguard.core.Report;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name="audits", indexes={@Index(name="idx_audit_verdict_time", columnList="verdict, auditedAt"),
    @Index(name="idx_audit_time", columnList="auditedAt")})
public class AuditRecord {
    @Id @Column(length=64) private String callId;
    private String agentId;
    private String fingerprint;
    private String policyVersion;
    private String verdict;
    private Instant auditedAt;
    private Instant callTime;
    private String language;
    private long engineMicros;
    @Lob private String reportJson;
    @ElementCollection
    @CollectionTable(name="audit_findings", joinColumns=@JoinColumn(name="call_id"))
    private List<FindingIndex> findingIndex = new ArrayList<>();

    @Embeddable public static class FindingIndex {
        String policyId;
        String severity;
        protected FindingIndex() {}
        FindingIndex(Report.Finding f) { policyId = f.policyId(); severity = f.severity().name(); }
    }
    protected AuditRecord() {}
    AuditRecord(Report r, String fingerprint, Instant callTime, String language, long engineMicros, String json) {
        this.callId = r.callId();
        this.agentId = r.agentId();
        this.verdict = r.verdict().name();
        this.policyVersion = r.policyVersion();
        this.fingerprint = fingerprint;
        this.auditedAt = Instant.now();
        this.callTime = callTime;
        this.language = language;
        this.engineMicros = engineMicros;
        this.reportJson = json;
        r.findings().forEach(f -> findingIndex.add(new FindingIndex(f)));
    }
    String fingerprint() { return fingerprint; }
    String json() { return reportJson; }
}

