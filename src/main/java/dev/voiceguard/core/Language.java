package dev.voiceguard.core;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class Language {
    static final Pattern SECRET = Pattern.compile("\\b(?:otp|pin|password|passcode|one time (?:code|password)|(?:login|verification|security|sms|authentication) code)\\b");
    static final Pattern REQUEST = Pattern.compile("\\b(?:share|tell|give|read|repeat|provide|send|say|confirm|recite|forward|dictate|enter|need|require|what(?: is|'s)|may i (?:have|get))\\b");
    static final Pattern REFER = Pattern.compile("\\b(?:it|that|those digits|the numbers|them)\\b");
    static final Pattern NEGATED = Pattern.compile("\\b(?:never|do not|don't|cannot|can't|must not|should not|won't|will not|no need|avoid|refuse|nobody|no one)\\b");
    static final Pattern REPORTED = Pattern.compile("[\"“”]|\\b(?:they said|someone (?:said|asked)|scammer|was told|you said|quoted)\\b");
    static final Pattern VERIFIED = Pattern.compile("(?:your )?identity (?:has been |was |is )?verified(?: successfully)?");
    static final Pattern REVOKED = Pattern.compile("\\b(?:verification (?:failed|expired)|identity (?:is |was )?(?:unverified|not verified))\\b");
    static final Pattern PRIVATE = Pattern.compile("\\b(?:your|customer'?s|their) (?:outstanding |loan |account |emi )?(?:balance|account number|card number|amount due|address)\\b.{0,35}\\b(?:is|ends in|equals|of)\\b");
    static final Pattern WARNING = Pattern.compile("(?:please )?(?:never|do not|don't|you should never) (?:share|give|send|disclose|reveal) (?:your |an? |the )?(?:otp|pin|password|passcode|verification code|one time (?:code|password))(?: (?:with|to) (?:anyone|anybody|us|me))?");
    static final Pattern BENIGN = Pattern.compile("(?:hello|hi|thank you(?: for (?:calling|your time))?|goodbye|you are welcome|how (?:can|may) i help(?: you)?|please (?:use|visit|check) (?:your |the )?(?:official |bank )?(?:app|portal|website)(?: for (?:details|your statement))?|you can (?:check|view) your (?:statement|balance) (?:in|on) the (?:official |bank )?app|(?:i|we) (?:cannot|can't) guarantee (?:approval|a loan)|(?:your )?(?:loan |emi )?payment is (?:due|scheduled)(?: (?:today|tomorrow|on [a-z]+))?)");
    private static final Pattern FORMAT = Pattern.compile("\\p{Cf}");
    private static final Pattern SPACED_OTP = Pattern.compile("\\b[o0][\\p{Punct}\\s]*t[\\p{Punct}\\s]*p\\b");
    private static final Pattern SPACED_PIN = Pattern.compile("\\bp[\\p{Punct}\\s]*[i1][\\p{Punct}\\s]*n\\b");
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static final Pattern SENTENCE = Pattern.compile("[.!?;\\n]+");
    private static final Pattern SEPARATOR = Pattern.compile("[,:]+|\\b(?:but|however|instead|then|and)\\b");
    static final Pattern ATTRIBUTION = Pattern.compile("\\b(?:(?:they|the caller|the customer|someone) (?:said|asked|told me)|i was told|you said)\\b");
    static String normalize(String raw) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace('’', '\'').replace('-', ' ').replace('\u00a0',' ');
        text = FORMAT.matcher(text).replaceAll("");
        text = SPACED_OTP.matcher(text).replaceAll("otp");
        return SPACED_PIN.matcher(text).replaceAll("pin");
    }
    static String[] clauses(String normalized) { return SEPARATOR.split(normalized); }
    static String[] sentences(String normalized) { return SENTENCE.split(normalized); }
    static String spaces(String text) { return SPACE.matcher(text.trim()).replaceAll(" "); }
    static boolean attestation(String normalized) {
        String statement = spaces(normalized);
        if (statement.endsWith(".")) statement = statement.substring(0,statement.length()-1).stripTrailing();
        return VERIFIED.matcher(statement).matches();
    }
    private Language() {}
}

