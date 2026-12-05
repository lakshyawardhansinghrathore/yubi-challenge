package dev.voiceguard.core;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

public record Transcript(String callId, String agentId, String language, Instant timestamp, List<Turn> turns) {
    public enum Speaker { AGENT, CUSTOMER }
    public record Turn(int turnId, Speaker speaker, String message, Instant timestamp) {}
    private static final Pattern ID = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{0,63}");
    private static final Pattern LANGUAGE = Pattern.compile("[a-zA-Z]{2,3}(?:-[a-zA-Z]{2,8})?");
    private static final Instant MIN_TIME = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant MAX_TIME = Instant.parse("9999-12-31T23:59:59.999999999Z");

    public Transcript {
        require(callId != null && ID.matcher(callId).matches(), "invalid callId");
        require(agentId != null && ID.matcher(agentId).matches(), "invalid agentId");
        require(language != null && LANGUAGE.matcher(language).matches(), "invalid language");
        require(timestamp != null && !timestamp.isBefore(MIN_TIME) && !timestamp.isAfter(MAX_TIME), "invalid call timestamp");
        require(turns != null && !turns.isEmpty() && turns.size() <= 128, "expected 1 to 128 turns");
        int previous = 0;
        int characters = 0;
        Instant lastTime = timestamp;
        for (Turn turn : turns) {
            require(turn != null && turn.turnId() > previous, "turn IDs must increase from a positive value");
            require(turn.speaker() != null, "speaker required");
            require(turn.message() != null && !turn.message().isBlank() && turn.message().length() <= 2048, "invalid message length");
            characters += turn.message().length();
            require(characters <= 32768, "call exceeds character limit");
            if (turn.timestamp() != null) {
                require(!turn.timestamp().isBefore(lastTime) && !turn.timestamp().isAfter(MAX_TIME), "invalid turn timestamp");
                lastTime = turn.timestamp();
            }
            previous = turn.turnId();
        }
        turns = List.copyOf(turns);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}

