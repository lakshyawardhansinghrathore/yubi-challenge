package dev.voiceguard.api;

import com.fasterxml.jackson.databind.JsonNode;
import dev.voiceguard.core.*;
import dev.voiceguard.store.*;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class Api {
    private final Audits audits;
    private final AuditRepository repo;
    private final BatchProcessor batch;
    private final PolicyBook policies;
    public Api(Audits audits, AuditRepository repo, BatchProcessor batch, PolicyBook policies) {
        this.audits=audits; this.repo=repo; this.batch=batch; this.policies=policies;
    }
    @PostMapping("/audits") ResponseEntity<Report> audit(@RequestBody Transcript input) {
        var result = audits.submit(input);
        return ResponseEntity.status(result.created()?201:200).body(result.report());
    }
    @PostMapping("/audits/batch") List<BatchProcessor.Item> batch(@RequestBody JsonNode items) { return batch.submit(items); }
    @GetMapping("/audits/{id}") Report get(@PathVariable String id) { return audits.get(id); }
    @GetMapping("/audits") Map<String,Object> list(@RequestParam(defaultValue="") String q,
            @RequestParam(required=false) Report.Verdict verdict, @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100 || q.length() > 64) throw new IllegalArgumentException();
        var rows = repo.search(q, verdict == null ? "" : verdict.name(), PageRequest.of(page,size));
        return Map.of("items",rows.getContent(),"total",rows.getTotalElements(),"page",page,"size",size);
    }
    @GetMapping("/metrics") Map<String,Object> metrics() { return audits.metrics(); }
    @GetMapping("/policies") Map<String,Object> policies() { return Map.of("version",policies.version(),"items",policies.catalog()); }
    @GetMapping("/health") Map<String,Object> health() {
        return Map.of("status","UP","externalAI",false,"queuedItems",batch.queuedItems());
    }
}

