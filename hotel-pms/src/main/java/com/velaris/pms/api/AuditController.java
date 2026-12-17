package com.velaris.pms.api;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.domain.AuditEntry;
import com.velaris.pms.repository.AuditEntryRepository;

@RestController
public class AuditController {

    private final AuditEntryRepository auditEntries;

    public AuditController(AuditEntryRepository auditEntries) {
        this.auditEntries = auditEntries;
    }

    /** GET /api/audit?limit=50  (newest first) */
    @GetMapping("/api/audit")
    public List<AuditEntry> latest(@RequestParam(defaultValue = "50") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return auditEntries.findAllByOrderByIdDesc(PageRequest.of(0, safeLimit));
    }
}
