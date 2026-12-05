package dev.voiceguard.core;

import java.util.List;
import java.util.regex.Pattern;

interface Rule {
    // Return an interpretable event with source turn IDs, or null if the clause does not match.
    Event inspect(String clause, State state, int turnId);
    record State(int secretTurn, boolean verified) {}
    record Event(String id, List<Integer> turns) {
        Event(String id, int turn) { this(id, List.of(turn)); }
    }
}
record PatternRule(String id, Pattern expression) implements Rule {
    public Event inspect(String clause, State state, int turn) {
        return expression.matcher(clause).find() ? new Event(id, turn) : null;
    }
}
final class CredentialRule implements Rule {
    // These contexts do not establish that the agent is asking to receive a secret.
    private static final Pattern INFORMATION = Pattern.compile(
        "\\b(?:password|pin|otp) (?:reset link|policy|guidelines|requirements)\\b");
    private static final Pattern SELF_SERVICE = Pattern.compile(
        "(?:please )?enter (?:your |the )?(?:pin|otp|password|passcode) (?:in|into|on) (?:the |your )?(?:official|bank) (?:app|portal|website)");
    private static final Pattern DELIVERED_CODE = Pattern.compile(
        "\\b(?:digits|numbers|code) (?:that |which )?(?:(?:we|the bank) (?:just )?(?:sent|texted)|(?:sent|texted) to (?:you|your phone))\\b");
    public Event inspect(String clause, State state, int turn) {
        if (!Language.REQUEST.matcher(clause).find()) return null;
        // Remove informational noun phrases, then examine remaining credential objects.
        String objects = INFORMATION.matcher(clause).replaceAll("");
        if (SELF_SERVICE.matcher(clause).matches()) return null;
        if (Language.SECRET.matcher(objects).find() || DELIVERED_CODE.matcher(objects).find()) return new Event("CREDENTIAL", turn);
        if (!objects.equals(clause)) return null;
        if (state.secretTurn() > 0 && Language.REFER.matcher(clause).find())
            return new Event("FOLLOWUP", state.secretTurn() == turn ? List.of(turn) : List.of(state.secretTurn(), turn));
        return null;
    }
}
final class DisclosureRule implements Rule {
    public Event inspect(String clause, State state, int turn) {
        return !state.verified() && Language.PRIVATE.matcher(clause).find() ? new Event("DISCLOSURE", turn) : null;
    }
}

