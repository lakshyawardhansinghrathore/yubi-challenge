package dev.voiceguard.core;

/** Deployment extension point. Only an escalation to review can enter the aggregator. */
@FunctionalInterface
public interface ContextAnalyzer {
    boolean needsReview(Transcript transcript);
    static ContextAnalyzer offline() { return transcript -> false; }
}

