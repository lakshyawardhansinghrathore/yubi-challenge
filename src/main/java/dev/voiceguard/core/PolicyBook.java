package dev.voiceguard.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.voiceguard.core.Report.Severity;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Pattern;

public final class PolicyBook {
    public record Definition(String id, Severity severity, String description, String expression) {}
    public record Configuration(String revision, List<Definition> policies) {}
    private final Map<String, Definition> policies;
    private final List<Rule> rules;
    private final String version;

    public PolicyBook(InputStream input) throws IOException {
        final int maxBytes = 256 * 1024;
        byte[] bytes = input.readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) throw new IllegalArgumentException("Catalog exceeds 256 KiB");
        Configuration config = new ObjectMapper().readValue(bytes, Configuration.class);
        if (config.revision() == null || !config.revision().matches("[A-Za-z0-9._-]{1,80}")
                || config.policies() == null || config.policies().size() > 128)
            throw new IllegalArgumentException("Invalid policy registry header");
        Map<String, Definition> definitions = new LinkedHashMap<>();
        List<Rule> compiled = new ArrayList<>();
        for (Definition policy : config.policies()) {
            if (policy == null || policy.id() == null || !policy.id().matches("[A-Z][A-Z0-9_]{0,63}")
                    || definitions.putIfAbsent(policy.id(), policy) != null || policy.severity() == null
                    || policy.description() == null || policy.description().isBlank()
                    || (policy.expression() != null && policy.expression().isBlank()))
                throw new IllegalArgumentException("Invalid policy catalog");
            if (policy.expression() == null && !Set.of("CREDENTIAL","FOLLOWUP","DISCLOSURE","UNCERTAIN").contains(policy.id()))
                throw new IllegalArgumentException("Policy has no detector: " + policy.id());
            if (policy.expression() != null) compiled.add(new PatternRule(policy.id(), Pattern.compile(policy.expression())));
        }
        for (String id : List.of("CREDENTIAL", "FOLLOWUP", "DISCLOSURE", "UNCERTAIN"))
            Objects.requireNonNull(definitions.get(id), "Missing required policy " + id);
        if (definitions.get("UNCERTAIN").severity() != Severity.REVIEW)
            throw new IllegalArgumentException("Uncertainty requires review severity");
        compiled.add(new CredentialRule());
        compiled.add(new DisclosureRule());
        rules = List.copyOf(compiled);
        policies = Collections.unmodifiableMap(definitions);
        version = config.revision() + "-" + digest(bytes).substring(0, 16);
    }
    public static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    public String version() { return version; }
    public Collection<Definition> catalog() { return policies.values(); }
    Definition get(String id) { return Objects.requireNonNull(policies.get(id)); }
    List<Rule> rules() { return rules; }
}

