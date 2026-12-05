package dev.voiceguard.store;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface AuditRepository extends JpaRepository<AuditRecord,String> {
    interface Summary {
        String getCallId(); String getAgentId(); String getVerdict(); String getPolicyVersion(); Instant getAuditedAt();
    }
    interface Count { String getLabel(); long getTotal(); }
    @Query("select a.callId as callId,a.agentId as agentId,a.verdict as verdict,a.policyVersion as policyVersion,a.auditedAt as auditedAt from AuditRecord a where (:v='' or a.verdict=:v) and locate(lower(:q),lower(a.callId))>0 order by a.auditedAt desc,a.callId")
    Page<Summary> search(@Param("q") String q, @Param("v") String verdict, Pageable page);
    @Query("select a.verdict as label,count(a) as total from AuditRecord a group by a.verdict")
    List<Count> verdictCounts();
    @Query("select f.policyId as label,count(f) as total from AuditRecord a join a.findingIndex f group by f.policyId")
    List<Count> categories();
    @Query("select count(f) from AuditRecord a join a.findingIndex f where f.severity='CRITICAL'")
    long critical();
    @Query("select coalesce(avg(a.engineMicros),0.0) from AuditRecord a") double meanEngineMicros();
}

