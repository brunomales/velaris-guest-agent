package com.velaris.pms.domain;

import java.time.Instant;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/**
 * Something a guest asked for through the assistant.
 * Write actions never change a reservation directly: they create a request first.
 */
@Entity
public class GuestRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Reservation reservation;

    @Enumerated(EnumType.STRING)
    private RequestType type;

    @Enumerated(EnumType.STRING)
    private RequestStatus status;

    private String details;                 // e.g. "towels, pillows"
    private LocalTime requestedCheckoutTime; // only for LATE_CHECKOUT

    /** Same key = same request. Protects against double execution when a call is retried. */
    @Column(unique = true, nullable = false)
    private String idempotencyKey;

    /** Conversation the request came from (e.g. "tg-123"), so the guest can be told the staff decision. */
    private String conversationId;

    private Instant createdAt;
    private String decidedBy;
    private Instant decidedAt;
    private String decisionNote;

    protected GuestRequest() {
        // required by JPA
    }

    public GuestRequest(Reservation reservation, RequestType type, RequestStatus status, String details,
                        LocalTime requestedCheckoutTime, String idempotencyKey, Instant createdAt,
                        String conversationId) {
        this.reservation = reservation;
        this.type = type;
        this.status = status;
        this.details = details;
        this.requestedCheckoutTime = requestedCheckoutTime;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
        this.conversationId = conversationId;
    }

    public void decide(RequestStatus decision, String staff, String note, Instant when) {
        this.status = decision;
        this.decidedBy = staff;
        this.decisionNote = note;
        this.decidedAt = when;
    }

    public Long getId() { return id; }
    public Reservation getReservation() { return reservation; }
    public RequestType getType() { return type; }
    public RequestStatus getStatus() { return status; }
    public String getDetails() { return details; }
    public LocalTime getRequestedCheckoutTime() { return requestedCheckoutTime; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public String getConversationId() { return conversationId; }
    public String getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecisionNote() { return decisionNote; }
}
