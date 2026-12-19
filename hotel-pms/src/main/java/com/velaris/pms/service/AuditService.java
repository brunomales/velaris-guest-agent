package com.velaris.pms.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.velaris.pms.domain.AuditEntry;
import com.velaris.pms.repository.AuditEntryRepository;

@Service
public class AuditService {

    public static final String AGENT = "agent";

    private final AuditEntryRepository auditEntries;
    private final Clock clock;

    public AuditService(AuditEntryRepository auditEntries, Clock clock) {
        this.auditEntries = auditEntries;
        this.clock = clock;
    }

    /**
     * Writes the entry in its OWN transaction (REQUIRES_NEW).
     * So when an action is rejected and its transaction is rolled back,
     * the record of the rejected attempt is still kept.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditEntry record(String actor, String action, String reservationId, Long requestId,
                             String outcome, String details) {
        return auditEntries.save(new AuditEntry(Instant.now(clock), actor, action, reservationId,
                requestId, outcome, details));
    }
}
