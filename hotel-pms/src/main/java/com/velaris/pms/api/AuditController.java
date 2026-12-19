package com.velaris.pms.api;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.domain.AuditEntry;
import com.velaris.pms.repository.AuditEntryRepository;
import com.velaris.pms.service.AuditService;

@RestController
public class AuditController {

    private final AuditEntryRepository auditEntries;
    private final AuditService audit;

    public AuditController(AuditEntryRepository auditEntries, AuditService audit) {
        this.auditEntries = auditEntries;
        this.audit = audit;
    }

    /**
     * POST /api/audit/agent-decision
     * The agent records every decision it makes. The guest's message text is NOT stored
     * (it may contain personal data); intent, policy action and decision are enough to audit.
     */
    @PostMapping("/api/audit/agent-decision")
    public void agentDecision(@RequestBody AgentDecision d) {
        String details = "conversation=" + d.conversationId()
                + ", intent=" + d.intent()
                + ", policyAction=" + d.policyAction()
                + ", category=" + d.category()
                + ", manipulation=" + d.manipulation()
                + ", staffAlert=" + d.staffAlert()
                + ", urgent=" + d.urgent();
        audit.record(AuditService.AGENT, "AGENT_DECISION", d.reservationId(), null, d.decision(), details);
    }

    public record AgentDecision(String conversationId, String reservationId, String intent,
                                String policyAction, String category, String decision, boolean manipulation,
                                boolean staffAlert, boolean urgent) {
    }

    /** GET /api/audit?limit=50  (newest first) */
    @GetMapping("/api/audit")
    public List<AuditEntry> latest(@RequestParam(defaultValue = "50") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return auditEntries.findAllByOrderByIdDesc(PageRequest.of(0, safeLimit));
    }
}
