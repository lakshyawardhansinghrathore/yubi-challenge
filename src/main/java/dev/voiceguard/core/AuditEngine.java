package dev.voiceguard.core;

import dev.voiceguard.core.Report.*;
import dev.voiceguard.core.Transcript.*;
import java.util.*;

public final class AuditEngine {
    public static final class InvalidReport extends IllegalStateException {
        InvalidReport(String reason) { super(reason); }
    }
    private final PolicyBook book;
    private final ContextAnalyzer context;
    private static final Set<String> SUMMARY_SUFFIXES = Set.of("", " mentioning an authentication secret",
        " about protected account details", " reporting identity verification");
    public AuditEngine(PolicyBook book, ContextAnalyzer context) {
        this.book = book;
        this.context = context;
    }

    public Report audit(Transcript call) {
        Set<Finding> findings = new LinkedHashSet<>();
        List<Evidence> evidence = new ArrayList<>();
        int secretTurn = 0;
        boolean verified = false;
        boolean agentSeen = false;
        for (Turn turn : call.turns()) {
            int id = turn.turnId();
            String text = Language.normalize(turn.message());
            boolean agent = turn.speaker() == Speaker.AGENT;
            if (agent) {
                agentSeen = true;
                // Establish verification only from a complete affirmative turn. A question
                // or conditional fragment can have the same words after punctuation splitting.
                boolean attestation = Language.attestation(text);
                boolean sawClause = false;
                for (String sentence : Language.sentences(text)) {
                  boolean reported = false;
                  for (String part : Language.clauses(sentence)) {
                    String clause = Language.spaces(part);
                    if (clause.isEmpty()) continue;
                    sawClause = true;
                    if (Language.SECRET.matcher(clause).find()) secretTurn = id;
                    if (Language.REVOKED.matcher(clause).find()) verified = false;
                    if (attestation) verified = true;
                    boolean warning = Language.WARNING.matcher(clause).matches();
                    boolean covered = warning || attestation || Language.BENIGN.matcher(clause).matches();
                    reported |= Language.ATTRIBUTION.matcher(clause).find();
                    boolean ambiguous = reported || Language.NEGATED.matcher(clause).find() || Language.REPORTED.matcher(clause).find();
                    boolean matched = false;
                    for (Rule rule : book.rules()) {
                        Rule.Event event = rule.inspect(clause, new Rule.State(secretTurn, verified), id);
                        if (event != null) {
                            if (warning && (event.id().equals("CREDENTIAL") || event.id().equals("FOLLOWUP"))) continue;
                            if (covered && ambiguous && event.id().equals("GUARANTEE")) continue;
                            matched = true;
                            findings.add(finding(ambiguous ? "UNCERTAIN" : event.id(), event.turns()));
                        }
                    }
                    if (!covered && !matched) findings.add(finding("UNCERTAIN", List.of(id)));
                  }
                }
                if (!sawClause) findings.add(finding("UNCERTAIN", List.of(id)));
            }
            String summary = agent ? "Agent statement" : "Customer statement";
            if (Language.SECRET.matcher(text).find()) summary += " mentioning an authentication secret";
            else if (Language.PRIVATE.matcher(text).find()) summary += " about protected account details";
            else if (Language.attestation(text))
                summary += " reporting identity verification";
            evidence.add(new Evidence(id, turn.speaker(), summary));
            secretTurn = Language.SECRET.matcher(text).find() ? id : 0;
        }
        boolean review = !agentSeen || !call.language().toLowerCase(Locale.ROOT).matches("en(?:-[a-z]+)?");
        try { review |= context.needsReview(call); }
        catch (RuntimeException unavailable) { review = true; }
        if (review) findings.add(finding("UNCERTAIN", List.of(call.turns().getFirst().turnId())));
        List<Finding> result = List.copyOf(findings);
        Report report = new Report(call.callId(), call.agentId(), book.version(), verdict(result), result, evidence);
        verify(call, report);
        return report;
    }

    private Finding finding(String id, List<Integer> turns) {
        var policy = book.get(id);
        return new Finding(id, policy.severity(), turns, policy.description());
    }
    public static Verdict verdict(List<Finding> findings) {
        if (findings.stream().anyMatch(f -> f.severity() != Severity.REVIEW)) return Verdict.FAIL;
        return findings.isEmpty() ? Verdict.PASS : Verdict.REVIEW;
    }

    public void verify(Transcript call, Report report) {
        Map<Integer,Speaker> speakers = new HashMap<>();
        if (!call.callId().equals(report.callId()) || !call.agentId().equals(report.agentId())
                || !book.version().equals(report.policyVersion()) || report.turns().size() != call.turns().size()
                || report.verdict() != verdict(report.findings())) throw new InvalidReport("Invalid audit outcome");
        for (int i=0; i<call.turns().size(); i++) {
            Turn source = call.turns().get(i);
            Evidence publicTurn = report.turns().get(i);
            speakers.put(source.turnId(),source.speaker());
            String prefix = source.speaker() == Speaker.AGENT ? "Agent statement" : "Customer statement";
            String summary = publicTurn.summary();
            if (source.turnId() != publicTurn.turnId() || source.speaker() != publicTurn.speaker()
                    || summary == null || !summary.startsWith(prefix)
                    || !SUMMARY_SUFFIXES.contains(summary.substring(prefix.length())))
                throw new InvalidReport("Invalid public turn attribution");
        }
        for (Finding f : report.findings()) {
            var p = book.get(f.policyId());
            if (f.turnIds().isEmpty() || !speakers.keySet().containsAll(f.turnIds()) || f.severity() != p.severity()
                    || (f.severity() != Severity.REVIEW && speakers.get(f.turnIds().getLast()) != Speaker.AGENT)
                    || !p.description().equals(f.evidence())) throw new InvalidReport("Invalid evidence");
        }
    }
}

