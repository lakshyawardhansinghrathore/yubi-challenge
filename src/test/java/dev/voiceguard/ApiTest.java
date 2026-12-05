package dev.voiceguard;

import com.fasterxml.jackson.databind.*;
import dev.voiceguard.api.BatchProcessor;
import dev.voiceguard.core.*;
import dev.voiceguard.store.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:integration","spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc
class ApiTest {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;
    @Autowired Audits audits;
    @Autowired AuditRepository repo;
    @Autowired BatchProcessor processor;
    @Autowired org.springframework.transaction.support.TransactionTemplate outer;
    @Test void receiptRemainsCommittedAfterCallerRollback() throws Exception {
        var call=json.readValue(sample("safe").replace("demo-warning","outer-rollback"),Transcript.class);
        outer.executeWithoutResult(status->{
            assertTrue(audits.submit(call).created());
            status.setRollbackOnly();
        });
        assertFalse(audits.submit(call).created());
    }
    static String sample(String name) throws Exception { return Files.readString(Path.of("data",name+".json")); }
    @Test void endToEndEvaluation() throws Exception {
        String batch=sample("batch");
        var response=api.perform(post("/api/v1/audits/batch").contentType("application/json").content(batch))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var items=json.readTree(response);
        assertEquals(List.of("PASS","FAIL","REVIEW"),items.findValuesAsText("verdict"));
        for (var item:items) {
            api.perform(get("/api/v1/audits/"+item.path("callId").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verdict").value(item.path("verdict").asText()));
        }
        api.perform(get("/api/v1/metrics")).andExpect(jsonPath("$.critical").isNumber());
        api.perform(get("/api/v1/audits").param("q","demo-").param("verdict","FAIL")).andExpect(jsonPath("$.total").value(1));
        api.perform(get("/api/v1/policies")).andExpect(jsonPath("$.items[*].id",
            org.hamcrest.Matchers.hasItems("CREDENTIAL","FOLLOWUP","DISCLOSURE","UNCERTAIN")));
        api.perform(get("/api/v1/health")).andExpect(jsonPath("$.externalAI").value(false));
        System.out.println("Sample evaluation "+response);
    }
    @Test void replayAndConflict() throws Exception {
        String input=sample("safe").replace("demo-warning","replay-test");
        for (int code:List.of(201,200))
            api.perform(post("/api/v1/audits").contentType("application/json").content(input)).andExpect(status().is(code));
        api.perform(post("/api/v1/audits").contentType("application/json").content(input.replace("Hello","Goodbye")))
            .andExpect(status().isConflict());
    }
    @Test void concurrentReplay() throws Exception {
        var c=json.readValue(sample("unsafe").replace("demo-followup","race-test"),Transcript.class);
        try (var pool=Executors.newFixedThreadPool(8)) {
            List<Callable<Audits.Receipt>> jobs=Collections.nCopies(32,()->audits.submit(c));
            List<Audits.Receipt> receipts=new ArrayList<>();
            for(var f:pool.invokeAll(jobs)) receipts.add(f.get(10,TimeUnit.SECONDS));
            assertEquals(1,receipts.stream().filter(Audits.Receipt::created).count());
            assertEquals(1,receipts.stream().map(Audits.Receipt::report).distinct().count());
        }
    }
    @Test void invalidNeighborsAndLimits() throws Exception {
        String payload="[null,{},"+sample("safe").replace("demo-warning","batch-test")+"]";
        api.perform(post("/api/v1/audits/batch").contentType("application/json").content(payload))
            .andExpect(jsonPath("$[0].status").value(400)).andExpect(jsonPath("$[1].status").value(400))
            .andExpect(jsonPath("$[2].status").value(201));
        for(String bad:List.of("{}",sample("safe").replace("AGENT","SYSTEM"),sample("safe")+" {}",
                sample("safe").replace("\"2026-01-15T09:00:00Z\"","42"),
                sample("safe").replace("\"turnId\": 1","\"turnId\": 1.5"),
                sample("safe").replace("\"agent-demo\"","123"),
                sample("safe").replace("\"turnId\": 2","\"turnId\": 1"),sample("safe").replace("\"turnId\": 1","\"turnId\": 0, \"turnId\": 1")))
            api.perform(post("/api/v1/audits").contentType("application/json").content(bad)).andExpect(status().isBadRequest());
        api.perform(post("/api/v1/audits").contentType("application/json").content(" ".repeat(1048577))).andExpect(status().is(413));
        api.perform(get("/api/v1/audits/absent")).andExpect(status().isNotFound());
        api.perform(get("/api/v1/audits").param("size","-1")).andExpect(status().isBadRequest());
    }
}

