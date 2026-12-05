package dev.voiceguard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import dev.voiceguard.api.BatchProcessor;
import dev.voiceguard.core.*;
import dev.voiceguard.store.Audits;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BatchTest {
    @Test void saturatedQueueAndWorkerFailureHaveOrderedTerminalStatuses() throws Exception {
        var json=new ObjectMapper().findAndRegisterModules();
        var audits=mock(Audits.class);
        var gate=new CountDownLatch(1);
        var processing=new CountDownLatch(1);
        var invocations=new AtomicInteger();
        when(audits.submit(any())).thenAnswer(invocation->{
            processing.countDown();
            if (!gate.await(5,TimeUnit.SECONDS)) throw new IllegalStateException();
            if(invocations.incrementAndGet()==1) throw new IllegalStateException();
            var c=invocation.getArgument(0,Transcript.class);
            return new Audits.Receipt(new Report(c.callId(),c.agentId(),"test",Report.Verdict.PASS,List.of(),List.of()),true);
        });
        var batch=new BatchProcessor(audits,json,1,1);
        ArrayNode first=json.createArrayNode().add(json.readTree(ApiTest.sample("safe")));
        try(var caller=Executors.newSingleThreadExecutor()) {
            var slow=caller.submit(()->batch.submit(first));
            assertTrue(processing.await(3,TimeUnit.SECONDS));
            // Occupied worker leaves one queued slot. Trigger the gated release only after rejection is observable.
            var two=json.createArrayNode().add(first.get(0)).add(first.get(0));
            try(var second=Executors.newSingleThreadExecutor()) {
                var pending=second.submit(()->batch.submit(two));
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
                while(batch.queuedItems()!=1 && System.nanoTime()<deadline) Thread.onSpinWait();
                assertEquals(1,batch.queuedItems());
                assertEquals(429,batch.submit(first).getFirst().status());
                gate.countDown();
                assertEquals(500,slow.get().getFirst().status());
                var result=pending.get();
                assertEquals(201,result.getFirst().status());
                assertEquals(1,result.getLast().index());
                assertTrue(result.getLast().status()==429 || result.getLast().status()==201);
            }
        } finally { gate.countDown(); batch.stop(); }
    }
}

