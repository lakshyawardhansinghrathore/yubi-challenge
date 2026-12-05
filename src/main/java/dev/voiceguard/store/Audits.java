package dev.voiceguard.store;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.voiceguard.core.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Audits {
    public static class Conflict extends RuntimeException {}
    public static class Missing extends RuntimeException {}
    public record Receipt(Report report, boolean created) {}
    private final Object[] stripes = IntStream.range(0, 64).mapToObj(i -> new Object()).toArray();
    private final AuditRepository repo;
    private final EntityManager db;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final AuditEngine engine;
    public Audits(AuditRepository repo, EntityManager db, org.springframework.transaction.PlatformTransactionManager manager,
                  ObjectMapper json, AuditEngine engine) {
        this.repo = repo; this.db = db; this.json = json; this.engine = engine;
        this.tx = new TransactionTemplate(manager);
        this.tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    public Receipt submit(Transcript call) {
        try {
            String fingerprint = PolicyBook.digest(json.writeValueAsBytes(call));
            // Commit finishes before releasing the stripe. The database primary key is the final uniqueness constraint.
            synchronized (stripes[Math.floorMod(call.callId().hashCode(), stripes.length)]) {
                return tx.execute(status -> {
                    var existing = repo.findById(call.callId());
                    if (existing.isPresent()) {
                        if (!existing.get().fingerprint().equals(fingerprint)) throw new Conflict();
                        return new Receipt(decode(existing.get()), false);
                    }
                    long start = System.nanoTime();
                    Report report = engine.audit(call);
                    long micros = (System.nanoTime() - start) / 1000;
                    db.persist(new AuditRecord(report, fingerprint, call.timestamp(), call.language(), micros, encode(report)));
                    return new Receipt(report, true);
                });
            }
        } catch (JsonProcessingException e) { throw new IllegalStateException("Fingerprint encoding failed"); }
    }
    public Report get(String id) { return decode(repo.findById(id).orElseThrow(Missing::new)); }
    private String encode(Report report) {
        try { return json.writeValueAsString(report); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Report encoding failed"); }
    }
    private Report decode(AuditRecord row) {
        try { return json.readValue(row.json(), Report.class); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Unreadable audit record"); }
    }
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.SERIALIZABLE)
    public Map<String,Object> metrics() {
        var counts = new TreeMap<String,Long>(Map.of("PASS",0L,"REVIEW",0L,"FAIL",0L));
        repo.verdictCounts().forEach(row -> counts.put(row.getLabel(),row.getTotal()));
        return Map.of("counts",counts,"total",counts.values().stream().mapToLong(Long::longValue).sum(),
            "critical",repo.critical(),"categories",repo.categories(),"meanEngineMicros",repo.meanEngineMicros());
    }
}

