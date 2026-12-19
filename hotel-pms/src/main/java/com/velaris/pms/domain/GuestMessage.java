package com.velaris.pms.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * A guest's message that the agent passed to staff, so staff can read it on the dashboard.
 * Kept apart from the audit log (which never holds guest messages), stored with card and IBAN
 * numbers masked, and deleted automatically after the retention period.
 */
@Entity
public class GuestMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The agent decision (audit entry) this message belongs to. */
    @Column(unique = true, nullable = false)
    private Long auditEntryId;

    private String conversationId;

    @Column(length = 1200)
    private String text;

    private Instant receivedAt;
    private Instant expiresAt;

    protected GuestMessage() {
        // required by JPA
    }

    public GuestMessage(Long auditEntryId, String conversationId, String text, Instant receivedAt, Instant expiresAt) {
        this.auditEntryId = auditEntryId;
        this.conversationId = conversationId;
        this.text = text;
        this.receivedAt = receivedAt;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public Long getAuditEntryId() { return auditEntryId; }
    public String getConversationId() { return conversationId; }
    public String getText() { return text; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
