package com.velaris.pms.domain;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** One line in the audit log: who did what, when, and with what result. */
@Entity
public class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant timestamp;
    private String actor;          // "agent" or "staff:<name>"
    private String action;         // e.g. VERIFY_IDENTITY, CREATE_LATE_CHECKOUT_REQUEST
    private String reservationId;
    private Long requestId;
    private String outcome;        // e.g. SUCCESS, FAILED, REJECTED_BY_RULE
    private String details;

    protected AuditEntry() {
        // required by JPA
    }

    public AuditEntry(Instant timestamp, String actor, String action, String reservationId,
                      Long requestId, String outcome, String details) {
        this.timestamp = timestamp;
        this.actor = actor;
        this.action = action;
        this.reservationId = reservationId;
        this.requestId = requestId;
        this.outcome = outcome;
        this.details = details;
    }

    public Long getId() { return id; }
    public Instant getTimestamp() { return timestamp; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getReservationId() { return reservationId; }
    public Long getRequestId() { return requestId; }
    public String getOutcome() { return outcome; }
    public String getDetails() { return details; }
}
