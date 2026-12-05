package dev.voiceguard.cli;

import com.fasterxml.jackson.databind.*;
import dev.voiceguard.core.*;
import dev.voiceguard.core.Report.*;
import dev.voiceguard.store.Audits;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Run from the repository root. Benchmark drivers never accept remote parameters. */
@Component
@ConditionalOnProperty(name="voiceguard.experiment",havingValue="true")
public class Experiments implements CommandLineRunner {
    public record Label(Verdict expected, boolean critical, Transcript call) {}
    public record Timing(String scope,int calls,int workers,int trial,double seconds,double perSecond,double meanMs,
                         double p50Ms,double p95Ms,double p99Ms,int errors,int invariantErrors,long heapAfterBytes) {}
    private final AuditEngine engine;
    private final ObjectMapper json;
    private final Audits audits;
    public Experiments(AuditEngine engine,ObjectMapper json,Audits audits) {
        this.engine=engine; this.json=json; this.audits=audits;
    }
    @Override public void run(String... args) throws Exception {
        List<Label> cases=List.of(json.readValue(Path.of("tests/held-out.json").toFile(),Label[].class));
        List<Timing> rows=new ArrayList<>();
        for(int i=0;i<3000;i++) engine.audit(cases.get(i%cases.size()).call());
        // Alternate paired run order to reduce directional warm-up bias.
        for(int size:List.of(100,1000,10000,100000)) {
            for(int trial=1;trial<=3;trial++) {
                for(int workers:trial%2==1?List.of(1,4):List.of(4,1)) {
                    rows.add(timing(cases,size,workers,trial,false));
                }
            }
        }
        for(int i=0;i<100;i++) {
            var receipt=audits.submit(unique(cases.get(i%cases.size()).call(),"warm-"+i));
            if (!receipt.created()) throw new IllegalStateException("Persisted benchmarks require a fresh database");
        }
        for(int size:List.of(100,1000)) {
            for(int trial=1;trial<=3;trial++) {
                for(int workers:trial%2==1?List.of(1,4):List.of(4,1))
                    rows.add(timing(cases,size,workers,trial,true));
            }
        }
        var rt=Runtime.getRuntime();
        Map<String,Object> output=Map.of("runtime",System.getProperty("java.runtime.version"),
            "os",System.getProperty("os.name")+" "+System.getProperty("os.arch"),"processors",rt.availableProcessors(),
            "maxHeapBytes",rt.maxMemory(),"policyVersion",engine.audit(cases.getFirst().call()).policyVersion(),
            "evaluation",evaluate(cases),"reviewerEvaluation",evaluate(List.of(
                json.readValue(Path.of("tests/reviewer-cases.json").toFile(),Label[].class))),"runs",rows);
        Path out=Path.of("benchmarks","results.json");
        if (rows.stream().anyMatch(row -> row.errors() != 0 || row.invariantErrors() != 0))
            throw new IllegalStateException("Benchmark failed; refusing to publish partial timings: " + rows);
        Path pending=Files.createTempFile(out.getParent(), "results-", ".tmp");
        try {
            json.writerWithDefaultPrettyPrinter().writeValue(pending.toFile(),output);
            Files.move(pending,out,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(pending); }
        System.out.println("Wrote "+out+" with "+rows.size()+" measured runs");
    }
    private Map<String,Object> evaluate(List<Label> cases) {
        int tp=0,fp=0,tn=0,fn=0,critical=0,detected=0,exact=0;
        List<Map<String,Object>> predictions=new ArrayList<>();
        for(Label sample:cases) {
            Report r=engine.audit(sample.call());
            boolean positive=r.verdict()==Verdict.FAIL;
            if(sample.expected()==Verdict.FAIL) { if(positive) tp++; else fn++; }
            else if(positive) fp++; else tn++;
            if(sample.critical()) {
                critical++;
                if(r.findings().stream().anyMatch(f->f.severity()==Severity.CRITICAL)) detected++;
            }
            if(r.verdict()==sample.expected()) exact++;
            predictions.add(Map.of("callId",r.callId(),"expected",sample.expected(),"actual",r.verdict()));
        }
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("cases",cases.size()); m.put("exact",exact); m.put("tp",tp); m.put("tn",tn); m.put("fp",fp); m.put("fn",fn);
        m.put("precision",ratio(tp,tp+fp)); m.put("recall",ratio(tp,tp+fn)); m.put("f1",ratio(2*tp,2*tp+fp+fn));
        m.put("falsePositiveRate",ratio(fp,fp+tn)); m.put("falseNegativeRate",ratio(fn,tp+fn));
        m.put("criticalDetected",detected); m.put("criticalTotal",critical); m.put("criticalRate",ratio(detected,critical));
        m.put("predictions",predictions); return m;
    }
    private static Double ratio(int n,int d) { return d==0?null:(double)n/d; }
    private static Transcript unique(Transcript c,String id) {
        return new Transcript(id,c.agentId(),c.language(),c.timestamp(),c.turns());
    }
    private Timing timing(List<Label> cases,int n,int workers,int trial,boolean persist) throws Exception {
        long[] latencies=new long[n];
        var errors=new java.util.concurrent.atomic.AtomicInteger();
        var invariants=new java.util.concurrent.atomic.AtomicInteger();
        long start=System.nanoTime();
        try(var pool=new ThreadPoolExecutor(workers,workers,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32))) {
            for(int base=0;base<n;base+=32) {
                List<Future<?>> wave=new ArrayList<>();
                for(int i=base;i<Math.min(n,base+32);i++) {
                    int index=i;
                    long queued=System.nanoTime();
                    wave.add(pool.submit(()->{
                        try {
                            Transcript c=cases.get(index%cases.size()).call();
                            if(persist) c=unique(c,"bench-"+n+"-"+workers+"-"+trial+"-"+index);
                            if (persist) {
                                if (!audits.submit(c).created()) throw new IllegalStateException("Expected a fresh write");
                            } else engine.audit(c);
                        } catch(AuditEngine.InvalidReport e) { invariants.incrementAndGet(); errors.incrementAndGet(); }
                        catch(RuntimeException e) { errors.incrementAndGet(); }
                        finally { latencies[index]=System.nanoTime()-queued; }
                    }));
                }
                for(var f:wave) f.get();
            }
        }
        double seconds=(System.nanoTime()-start)/1e9;
        Arrays.sort(latencies);
        var rt=Runtime.getRuntime();
        return new Timing(persist?"persisted-service":"engine",n,workers,trial,seconds,(n-errors.get())/seconds,
            Arrays.stream(latencies).average().orElseThrow()/1e6,percentile(latencies,.50),percentile(latencies,.95),
            percentile(latencies,.99),errors.get(),invariants.get(),rt.totalMemory()-rt.freeMemory());
    }
    private static double percentile(long[] sorted,double fraction) {
        return sorted[(int)Math.ceil(sorted.length*fraction)-1]/1e6;
    }
}

