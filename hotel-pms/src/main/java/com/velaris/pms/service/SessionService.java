package com.velaris.pms.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.velaris.pms.domain.ConversationSession;
import com.velaris.pms.repository.ConversationSessionRepository;
import com.velaris.pms.repository.ReservationRepository;

/**
 * Conversation memory for the agent (policy: docs/policy.md, "Identity verification").
 * - A successful verification is remembered for 30 minutes.
 * - After 2 failed attempts the conversation is locked for 30 minutes (agent escalates to staff).
 */
@Service
public class SessionService {

    static final int MAX_FAILED_ATTEMPTS = 2;
    static final Duration VERIFICATION_TTL = Duration.ofMinutes(30);
    static final Duration LOCK_DURATION = Duration.ofMinutes(30);

    private final ConversationSessionRepository sessions;
    private final ReservationRepository reservations;
    private final IdentityService identityService;
    private final AuditService audit;
    private final Clock clock;

    public SessionService(ConversationSessionRepository sessions, ReservationRepository reservations,
                          IdentityService identityService, AuditService audit, Clock clock) {
        this.sessions = sessions;
        this.reservations = reservations;
        this.identityService = identityService;
        this.audit = audit;
        this.clock = clock;
    }

    /** Current state, without any identity check. */
    @Transactional
    public SessionView get(String conversationId) {
        return view(load(conversationId), false, false);
    }

    /**
     * Called for every guest message. If the message contained identity details
     * (last name + room number or reservation ID), they are checked; otherwise nothing is counted.
     */
    @Transactional
    public SessionView identify(String conversationId, String roomNumber, String reservationId, String lastName) {
        ConversationSession s = load(conversationId);
        boolean hasDetails = notBlank(lastName) && (notBlank(roomNumber) || notBlank(reservationId));
        if (!hasDetails) {
            return view(s, false, false);
        }

        if (s.getLockedAt() != null) {
            audit.record(AuditService.AGENT, "VERIFY_IDENTITY", null, null, "REFUSED_LOCKED",
                    "conversation=" + conversationId);
            return view(s, true, false);
        }

        VerificationResult result = identityService.verify(roomNumber, reservationId, lastName);
        Instant now = Instant.now(clock);
        if (result.verified()) {
            s.verified(result.reservationId(), now);
        } else {
            s.failed(MAX_FAILED_ATTEMPTS, now);
            if (s.getLockedAt() != null) {
                audit.record(AuditService.AGENT, "LOCK_CONVERSATION", null, null, "LOCKED",
                        "conversation=" + conversationId + ", failedAttempts=" + s.getFailedAttempts());
            }
        }
        sessions.save(s);
        return view(s, true, result.verified());
    }

    /** "/reset": forget everything about this conversation. */
    @Transactional
    public void reset(String conversationId) {
        sessions.deleteById(conversationId);
        audit.record(AuditService.AGENT, "RESET_CONVERSATION", null, null, "SUCCESS",
                "conversation=" + conversationId);
    }

    // Load the session and apply time limits (verification and lock expire after 30 minutes).
    private ConversationSession load(String conversationId) {
        Instant now = Instant.now(clock);
        ConversationSession s = sessions.findById(conversationId)
                .orElseGet(() -> sessions.save(new ConversationSession(conversationId, now)));

        if (s.getVerifiedAt() != null && s.getVerifiedAt().plus(VERIFICATION_TTL).isBefore(now)) {
            s.forgetVerification(now);
        }
        if (s.getLockedAt() != null && s.getLockedAt().plus(LOCK_DURATION).isBefore(now)) {
            s.unlock(now);
        }
        return s;
    }

    private SessionView view(ConversationSession s, boolean attempted, boolean verifiedNow) {
        var r = s.getReservationId() == null ? null : reservations.findById(s.getReservationId()).orElse(null);
        return new SessionView(s.getConversationId(), r != null, s.getReservationId(),
                r == null ? null : r.getGuest().getFirstName(),
                r == null ? null : r.getGuest().getLastName(),
                r == null ? null : r.getRoom().getNumber(),
                r != null && r.getGuest().isVip(),
                s.getFailedAttempts(), s.getLockedAt() != null, attempted, verifiedNow);
    }

    private static boolean notBlank(String v) {
        return v != null && !v.isBlank();
    }
}
