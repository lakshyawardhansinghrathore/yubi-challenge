package dev.voiceguard.api;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import dev.voiceguard.core.Transcript;
import dev.voiceguard.store.Audits;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class BatchProcessor {
    public record Item(int index, int status, String callId, String verdict, String error) {}
    private final ThreadPoolExecutor executor;
    private final Audits audits;
    private final ObjectMapper mapper;
    public BatchProcessor(Audits audits, ObjectMapper mapper, @Value("${voiceguard.workers}") int workers,
                          @Value("${voiceguard.queue}") int capacity) {
        this.audits = audits; this.mapper = mapper;
        executor = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(capacity),
            Thread.ofPlatform().name("audit-worker-", 0).factory(), new ThreadPoolExecutor.AbortPolicy());
    }
    public List<Item> submit(JsonNode calls) {
        if (!calls.isArray() || calls.isEmpty() || calls.size() > 128)
            throw new IllegalArgumentException("Batch requires 1 to 128 items");
        List<CompletableFuture<Item>> pending = new ArrayList<>();
        for (int i=0; i<calls.size(); i++) {
            int index = i;
            try { pending.add(CompletableFuture.supplyAsync(() -> run(index, calls.get(index)), executor)); }
            catch (RejectedExecutionException full) {
                pending.add(CompletableFuture.completedFuture(new Item(index,429,null,null,"queue full; retry item")));
            }
        }
        return pending.stream().map(CompletableFuture::join).toList();
    }
    private Item run(int index, JsonNode node) {
        Transcript call;
        try {
            call = Objects.requireNonNull(mapper.treeToValue(node, Transcript.class));
        } catch (JsonProcessingException | IllegalArgumentException | NullPointerException badInput) {
            return new Item(index,400,null,null,"invalid transcript");
        }
        try {
            var receipt = audits.submit(call);
            return new Item(index,receipt.created()?201:200,call.callId(),receipt.report().verdict().name(),null);
        } catch (Audits.Conflict e) { return new Item(index,409,call.callId(),null,"call ID conflict"); }
        catch (RuntimeException e) { return new Item(index,500,call.callId(),null,"processing error"); }
    }
    public int queuedItems() { return executor.getQueue().size(); }
    @PreDestroy public void stop() { executor.close(); }
}

