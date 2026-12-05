package dev.voiceguard.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.voiceguard.api.BatchProcessor;
import dev.voiceguard.store.Audits;
import dev.voiceguard.core.Report;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="voiceguard.evaluate",havingValue="true")
public class Evaluation implements CommandLineRunner {
    private final BatchProcessor batch;
    private final Audits audits;
    private final ObjectMapper json;
    public Evaluation(BatchProcessor batch, Audits audits, ObjectMapper json) {
        this.batch=batch; this.audits=audits; this.json=json;
    }
    public void run(String... args) throws Exception {
        try(var in=getClass().getResourceAsStream("/static/examples.json")) {
            var inputs=json.readTree(in);
            var results=batch.submit(inputs);
            var expected=List.of("PASS","FAIL","REVIEW");
            if(!expected.equals(results.stream().map(BatchProcessor.Item::verdict).toList()))
                throw new IllegalStateException("Unexpected sample verdicts");
            for(var item:results) {
                var report=audits.get(item.callId());
                if (item.status()!=201 || !report.verdict().name().equals(item.verdict()))
                    throw new IllegalStateException("Evaluation requires fresh persisted reports");
                System.out.println(json.writeValueAsString(report));
            }
            var unsafe=audits.get(results.get(1).callId());
            if (unsafe.findings().stream().noneMatch(f -> f.policyId().equals("FOLLOWUP")
                    && f.severity()==Report.Severity.CRITICAL && f.turnIds().equals(List.of(1,2))))
                throw new IllegalStateException("Critical sample is missing its cross-turn evidence");
            if(batch.submit(inputs).stream().anyMatch(item->item.status()!=200))
                throw new IllegalStateException("Replay did not return existing reports");
            var metrics=audits.metrics();
            if (!Long.valueOf(3).equals(metrics.get("total")) || !Long.valueOf(1).equals(metrics.get("critical")))
                throw new IllegalStateException("Unexpected sample metrics after replay");
            System.out.println("Evaluation metrics "+json.writeValueAsString(metrics));
        }
    }
}

