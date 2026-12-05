package dev.voiceguard.core;

import java.util.List;
import dev.voiceguard.core.Transcript.Speaker;

public record Report(String callId, String agentId, String policyVersion, Verdict verdict,
                     List<Finding> findings, List<Evidence> turns) {
    public enum Verdict { PASS, REVIEW, FAIL }
    public enum Severity { REVIEW, HIGH, CRITICAL }
    public record Finding(String policyId, Severity severity, List<Integer> turnIds, String evidence) {
        public Finding { turnIds = List.copyOf(turnIds); }
    }
    public record Evidence(int turnId, Speaker speaker, String summary) {}
    public Report {
        findings = List.copyOf(findings);
        turns = List.copyOf(turns);
    }
}

