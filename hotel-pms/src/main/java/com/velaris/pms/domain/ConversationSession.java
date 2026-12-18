package com.velaris.pms.domain;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * What the assistant remembers about one conversation (e.g. one Telegram chat):
 * who the guest is (after identity verification) and how many checks failed.
 */
@Entity
public class ConversationSession {

    @Id
    private String conversationId;     // e.g. "tg-123456789"

    private String reservationId;      // set after successful verification
    private Instant verifiedAt;
    private int failedAttempts;
    private Instant lockedAt;          // set after too many failed attempts
    private Instant updatedAt;

    protected ConversationSession() {
        // required by JPA
    }

    public ConversationSession(String conversationId, Instant now) {
        this.conversationId = conversationId;
        this.updatedAt = now;
    }

    public void verified(String reservationId, Instant now) {
        this.reservationId = reservationId;
        this.verifiedAt = now;
        this.failedAttempts = 0;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public void failed(int maxAttempts, Instant now) {
        this.reservationId = null;
        this.verifiedAt = null;
        this.failedAttempts++;
        if (failedAttempts >= maxAttempts) {
            this.lockedAt = now;
        }
        this.updatedAt = now;
    }

    public void forgetVerification(Instant now) {
        this.reservationId = null;
        this.verifiedAt = null;
        this.updatedAt = now;
    }

    public void unlock(Instant now) {
        this.failedAttempts = 0;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public String getConversationId() { return conversationId; }
    public String getReservationId() { return reservationId; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public int getFailedAttempts() { return failedAttempts; }
    public Instant getLockedAt() { return lockedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
