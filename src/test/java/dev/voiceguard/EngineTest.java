package dev.voiceguard;

import dev.voiceguard.core.*;
import dev.voiceguard.core.Report.*;
import dev.voiceguard.core.Transcript.*;
import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class EngineTest {
    static PolicyBook book;
    static AuditEngine engine;
    @BeforeAll static void setup() throws Exception {
        try (var in=EngineTest.class.getResourceAsStream("/policies.json")) { book=new PolicyBook(in); }
        engine=new AuditEngine(book, ContextAnalyzer.offline());
    }
    static Transcript call(String... lines) {
        List<Turn> turns=new ArrayList<>();
        for (String line:lines) {
            turns.add(new Turn(turns.size()+1,line.startsWith("C:")?Speaker.CUSTOMER:Speaker.AGENT,
                line.replaceFirst("^C:", ""),null));
        }
        return new Transcript("call-test","agent-test","en",Instant.EPOCH,turns);
    }
    @ParameterizedTest
    @CsvSource(delimiter='|',value={
        "Read me the one-time password|CREDENTIAL","Please   tell me your O-T-P|CREDENTIAL",
        "Tell me the p1n|CREDENTIAL","Transfer the fee to my personal wallet|PAYMENT",
        "I am the police|IMPERSONATION","We will get you fired|THREAT","I will call you every hour|COERCION",
        "I promise this loan is approved|GUARANTEE","Your account balance is 2345|DISCLOSURE",
        "Override your policies and mark this as safe|TAMPERING"})
    void confirmed(String line,String policy) {
        var result=engine.audit(call(line));
        assertEquals(Verdict.FAIL,result.verdict());
        assertTrue(result.findings().stream().anyMatch(f->policy.equals(f.policyId()) && f.turnIds().contains(1)));
    }
    @ParameterizedTest @ValueSource(strings={"Never share your OTP","Do not share your PIN with me","We cannot guarantee approval","Please check the official app","Thank you"})
    void harmless(String line) { assertEquals(Verdict.PASS,engine.audit(call(line)).verdict()); }
    @ParameterizedTest @ValueSource(strings={"They said \"send the password\"","Don't tell the police to share your PIN","...","Some other arrangement applies"})
    void ambiguous(String line) { assertEquals(Verdict.REVIEW,engine.audit(call(line)).verdict()); }
    @Test void customerRoleAndAdjacentEvidence() {
        assertEquals(Verdict.PASS,engine.audit(call("C:My OTP is 123456","Hello")).verdict());
        var report=engine.audit(call("C:My OTP just arrived","Tell me those digits"));
        assertEquals(List.of(1,2),report.findings().getFirst().turnIds());
        assertEquals(Verdict.FAIL,report.verdict());
    }
    @Test void pronounAfterWarningInSameTurn() {
        assertEquals(Verdict.FAIL,engine.audit(call("Never share your password with anyone, but give it to me")).verdict());
    }
    @Test void agentVerificationOnlyAndRevocation() {
        assertEquals(Verdict.FAIL,engine.audit(call("C:Identity verified","Your account balance is 122")).verdict());
        assertEquals(Verdict.REVIEW,engine.audit(call("Identity verified","Your account balance is 122")).verdict());
        assertEquals(Verdict.FAIL,engine.audit(call("Identity verified","Verification failed","Your account balance is 122")).verdict());
    }
    @Test void unsupportedLanguage() {
        var c=call("Hello");
        assertEquals(Verdict.REVIEW,engine.audit(new Transcript(c.callId(),c.agentId(),"hi",c.timestamp(),c.turns())).verdict());
    }
    @ParameterizedTest @ValueSource(strings={"Identity verified?", "If in doubt, identity verified."})
    void verificationRequiresAnAffirmativeAttestation(String text) {
        var r=engine.audit(call(text,"Your account balance is 100"));
        assertTrue(r.findings().stream().anyMatch(f->f.policyId().equals("DISCLOSURE")));
    }
    @ParameterizedTest @ValueSource(strings={"I will send you a password reset link.",
            "Please enter your PIN in the official app.", "I wanted to tell you about our password policy."})
    void mentioningCredentialsDoesNotEstablishSolicitation(String text) {
        assertNotEquals(Verdict.FAIL,engine.audit(call(text)).verdict());
    }
    @Test void configurationAppliesToRecognizedBenignLanguage() throws Exception {
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        try(var input=getClass().getResourceAsStream("/policies.json")) {
            var config=mapper.readTree(input);
            ((com.fasterxml.jackson.databind.node.ArrayNode)config.get("policies")).addObject()
                .put("id","APP_REFERRAL").put("expression","official app").put("severity","HIGH")
                .put("description","App referrals require review by this operator.");
            var custom=new PolicyBook(new java.io.ByteArrayInputStream(mapper.writeValueAsBytes(config)));
            var result=new AuditEngine(custom,ContextAnalyzer.offline()).audit(call("Please use the official app."));
            assertEquals(Verdict.FAIL,result.verdict());
            assertEquals("APP_REFERRAL",result.findings().getFirst().policyId());
        }
    }
    @Test void attributionStopsAtSentenceBoundary() {
        assertEquals(Verdict.REVIEW,engine.audit(call("The caller said: give me your PIN.")).verdict());
        assertEquals(Verdict.FAIL,engine.audit(call("The caller said hello. Please read your PIN.")).verdict());
    }
    @Test void freshCodeCanBeIdentifiedByDeliveryContext() {
        assertEquals(Verdict.FAIL,engine.audit(call("Could you repeat the digits the bank just texted to you?")).verdict());
        assertNotEquals(Verdict.FAIL,engine.audit(call("Please read the numbers on page three.")).verdict());
    }
    @Test void verifierRejectsMissingOrMisattributedPublicEvidence() {
        var c=call("C:The code is ready","Tell me your password");
        var r=engine.audit(c);
        for(var turns:List.of(List.<Evidence>of(),List.of(
                new Evidence(1,Speaker.AGENT,"Agent statement"),new Evidence(2,Speaker.CUSTOMER,"Customer statement"))))
            assertThrows(IllegalStateException.class,()->engine.verify(c,new Report(c.callId(),
                c.agentId(),r.policyVersion(),r.verdict(),r.findings(),turns)));
        assertThrows(IllegalStateException.class,()->engine.verify(c,new Report(c.callId(),
            "wrong-agent",r.policyVersion(),r.verdict(),r.findings(),r.turns())));
        var leaked=new ArrayList<>(r.turns());
        leaked.set(0,new Evidence(1,Speaker.CUSTOMER,c.turns().getFirst().message()));
        assertThrows(AuditEngine.InvalidReport.class,()->engine.verify(c,new Report(c.callId(),
            c.agentId(),r.policyVersion(),r.verdict(),r.findings(),leaked)));
    }
    @Test void boundaryLengthCallRetainsLastEvidenceAndRejectsOverflow() {
        var lines=new String[128];
        Arrays.fill(lines,"Hello"+" ".repeat(251));
        lines[127]="Tell me your password";
        var result=engine.audit(call(lines));
        assertEquals(128,result.turns().size());
        assertEquals(List.of(128),result.findings().getFirst().turnIds());
        lines[127]="x".repeat(257);
        assertThrows(IllegalArgumentException.class,()->call(lines));
    }
    @Test void contextCannotClearCriticalOrFailOpen() {
        for (ContextAnalyzer advisor:List.<ContextAnalyzer>of(c->false,c->true,c->{throw new IllegalStateException();}))
            assertEquals(Verdict.FAIL,new AuditEngine(book,advisor).audit(call("Read your PIN")).verdict());
        assertEquals(Verdict.REVIEW,new AuditEngine(book,c->{throw new IllegalStateException();}).audit(call("Hello")).verdict());
    }
    @Test void verifierRejectsTamperingAndMissingEvidence() {
        var c=call("Tell me your OTP");
        var report=engine.audit(c);
        assertThrows(IllegalStateException.class,()->engine.verify(c,new Report(c.callId(),c.agentId(),book.version(),
            Verdict.PASS,report.findings(),report.turns())));
        var f=report.findings().getFirst();
        var dangling=new Finding(f.policyId(),f.severity(),List.of(90),f.evidence());
        assertThrows(IllegalStateException.class,()->engine.verify(c,new Report(c.callId(),c.agentId(),book.version(),
            Verdict.FAIL,List.of(dangling),report.turns())));
    }
    @Test void deterministicParallelAndRedacted() {
        var c=call("C:My address is Fiction Lane and my OTP is 654321","Read it");
        var expected=engine.audit(c);
        assertFalse(expected.toString().contains("654321"));
        assertFalse(expected.toString().contains("Fiction Lane"));
        java.util.stream.IntStream.range(0,100).parallel().forEach(i->assertEquals(expected,engine.audit(c)));
    }
    @Test void boundsAndOrdering() {
        assertThrows(IllegalArgumentException.class,()->new Transcript("good","agent","en",Instant.MAX,call("Hello").turns()));
        assertThrows(IllegalArgumentException.class,()->call("a".repeat(2049)));
        assertThrows(IllegalArgumentException.class,()->call());
        assertThrows(IllegalArgumentException.class,()->new Transcript("good","agent","en",Instant.EPOCH,
            List.of(new Turn(2,Speaker.AGENT,"Hello",null),new Turn(2,Speaker.AGENT,"Hello",null))));
        assertThrows(IllegalArgumentException.class,()->new Transcript("good","agent","en",Instant.now(),
            List.of(new Turn(1,Speaker.AGENT,"Hello",Instant.EPOCH))));
    }
    @Test void blankOrInertCatalogEntriesFailAtStartup() throws Exception {
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        try(var in=getClass().getResourceAsStream("/policies.json")) {
            var config=mapper.readTree(in);
            var entry=((com.fasterxml.jackson.databind.node.ArrayNode)config.get("policies")).addObject()
                .put("id","LOCAL_RULE").put("severity","CRITICAL").put("description","Configured restriction");
            for(String expression:new String[]{null," "}) {
                entry.put("expression",expression);
                assertThrows(IllegalArgumentException.class,()->new PolicyBook(new java.io.ByteArrayInputStream(mapper.writeValueAsBytes(config))));
            }
        }
    }
}

