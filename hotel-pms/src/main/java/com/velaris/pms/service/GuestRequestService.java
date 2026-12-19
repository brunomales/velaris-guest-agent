package com.velaris.pms.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestStatus;
import com.velaris.pms.domain.RequestType;
import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.repository.GuestRequestRepository;
import com.velaris.pms.repository.ReservationRepository;

/**
 * Write actions (policy: docs/policy.md):
 * - housekeeping request  -> AUTO: created as OPEN, staff just carry it out
 * - late check-out        -> APPROVAL: created as PENDING_APPROVAL, staff approve or reject
 * Every create call needs an idempotency key; the same key never creates a second request.
 */
@Service
public class GuestRequestService {

    static final Set<String> HOUSEKEEPING_ITEMS =
            Set.of("towels", "pillows", "toiletries", "bathrobe", "baby_cot", "cleaning");
    static final LocalTime STANDARD_CHECKOUT = Reservation.STANDARD_CHECKOUT;
    static final LocalTime LATEST_LATE_CHECKOUT = LocalTime.of(18, 0);

    private final GuestRequestRepository requests;
    private final ReservationRepository reservations;
    private final LateCheckoutService lateCheckoutService;
    private final AuditService audit;
    private final Clock clock;

    public GuestRequestService(GuestRequestRepository requests, ReservationRepository reservations,
                               LateCheckoutService lateCheckoutService, AuditService audit, Clock clock) {
        this.requests = requests;
        this.reservations = reservations;
        this.lateCheckoutService = lateCheckoutService;
        this.audit = audit;
        this.clock = clock;
    }

    // ---------- Housekeeping (AUTO) ----------

    public GuestRequest createHousekeeping(String reservationId, List<String> items, String idempotencyKey) {
        return createHousekeeping(reservationId, items, idempotencyKey, null);
    }

    @Transactional
    public GuestRequest createHousekeeping(String reservationId, List<String> items, String idempotencyKey,
                                           String conversationId) {
        final String action = "CREATE_HOUSEKEEPING_REQUEST";
        Optional<GuestRequest> duplicate = findDuplicate(idempotencyKey, action);
        if (duplicate.isPresent()) {
            return duplicate.get();
        }

        Reservation r = findReservation(reservationId);

        if (items == null || items.isEmpty()) {
            throw rejected(action, r, BusinessRuleException.badRequest("NO_ITEMS", "No items requested"));
        }
        List<String> normalized = items.stream().map(i -> i.trim().toLowerCase(Locale.ROOT)).toList();
        for (String item : normalized) {
            if (!HOUSEKEEPING_ITEMS.contains(item)) {
                throw rejected(action, r, BusinessRuleException.badRequest("ITEM_NOT_ALLOWED",
                        "Item not allowed: " + item + ". Allowed: " + HOUSEKEEPING_ITEMS));
            }
        }
        if (r.getStatus() != ReservationStatus.CHECKED_IN) {
            throw rejected(action, r, BusinessRuleException.conflict("NOT_IN_HOUSE", "Guest is not in the hotel"));
        }

        GuestRequest saved = requests.save(new GuestRequest(r, RequestType.HOUSEKEEPING, RequestStatus.OPEN,
                String.join(", ", normalized), null, idempotencyKey, now(), conversationId));
        audit.record(AuditService.AGENT, action, r.getId(), saved.getId(), "SUCCESS", saved.getDetails());
        return saved;
    }

    // ---------- Late check-out (APPROVAL) ----------

    public GuestRequest createLateCheckout(String reservationId, LocalTime requestedTime, String idempotencyKey) {
        return createLateCheckout(reservationId, requestedTime, idempotencyKey, null);
    }

    @Transactional
    public GuestRequest createLateCheckout(String reservationId, LocalTime requestedTime, String idempotencyKey,
                                           String conversationId) {
        final String action = "CREATE_LATE_CHECKOUT_REQUEST";
        Optional<GuestRequest> duplicate = findDuplicate(idempotencyKey, action);
        if (duplicate.isPresent()) {
            return duplicate.get();
        }

        Reservation r = findReservation(reservationId);

        if (requestedTime == null || !requestedTime.isAfter(STANDARD_CHECKOUT)
                || requestedTime.isAfter(LATEST_LATE_CHECKOUT)) {
            throw rejected(action, r, BusinessRuleException.badRequest("INVALID_TIME",
                    "Late check-out must be after " + STANDARD_CHECKOUT + " and at the latest " + LATEST_LATE_CHECKOUT));
        }

        LateCheckoutCheck check = lateCheckoutService.check(r);
        if (!check.eligible()) {
            throw rejected(action, r, BusinessRuleException.conflict(check.reason(), "Late check-out not possible"));
        }

        if (requests.existsByReservation_IdAndTypeAndStatus(r.getId(), RequestType.LATE_CHECKOUT,
                RequestStatus.PENDING_APPROVAL)) {
            throw rejected(action, r, BusinessRuleException.conflict("ALREADY_PENDING",
                    "A late check-out request is already waiting for approval"));
        }

        GuestRequest saved = requests.save(new GuestRequest(r, RequestType.LATE_CHECKOUT,
                RequestStatus.PENDING_APPROVAL, "Late check-out until " + requestedTime,
                requestedTime, idempotencyKey, now(), conversationId));
        audit.record(AuditService.AGENT, action, r.getId(), saved.getId(), "PENDING_APPROVAL", saved.getDetails());
        return saved;
    }

    // ---------- Staff decisions ----------

    @Transactional
    public GuestRequest approve(Long requestId, String staff) {
        requireStaff(staff);
        GuestRequest q = findRequest(requestId);
        String actor = "staff:" + staff;

        if (q.getStatus() == RequestStatus.APPROVED) {
            return q;   // approving twice (double click) changes nothing
        }
        if (q.getStatus() != RequestStatus.PENDING_APPROVAL) {
            throw BusinessRuleException.conflict("NOT_PENDING", "Request is " + q.getStatus());
        }

        if (q.getType() == RequestType.LATE_CHECKOUT) {
            // Check again: the room may have been booked since the guest asked.
            LateCheckoutCheck check = lateCheckoutService.check(q.getReservation());
            if (!check.eligible()) {
                audit.record(actor, "APPROVE_REQUEST", q.getReservation().getId(), q.getId(),
                        "REJECTED_BY_RULE", check.reason());
                throw BusinessRuleException.conflict(check.reason(), "Late check-out is no longer possible");
            }
            q.getReservation().changeCheckoutTime(q.getRequestedCheckoutTime());
        }

        q.decide(RequestStatus.APPROVED, staff, null, now());
        audit.record(actor, "APPROVE_REQUEST", q.getReservation().getId(), q.getId(), "APPROVED", q.getDetails());
        return q;
    }

    @Transactional
    public GuestRequest reject(Long requestId, String staff, String note) {
        requireStaff(staff);
        GuestRequest q = findRequest(requestId);

        if (q.getStatus() == RequestStatus.REJECTED) {
            return q;
        }
        if (q.getStatus() != RequestStatus.PENDING_APPROVAL) {
            throw BusinessRuleException.conflict("NOT_PENDING", "Request is " + q.getStatus());
        }

        q.decide(RequestStatus.REJECTED, staff, note, now());
        audit.record("staff:" + staff, "REJECT_REQUEST", q.getReservation().getId(), q.getId(), "REJECTED", note);
        return q;
    }

    /** Staff carried out a housekeeping request. Marking it done twice changes nothing. */
    @Transactional
    public GuestRequest complete(Long requestId, String staff) {
        requireStaff(staff);
        GuestRequest q = findRequest(requestId);

        if (q.getType() != RequestType.HOUSEKEEPING) {
            throw BusinessRuleException.badRequest("NOT_HOUSEKEEPING", "Only housekeeping requests can be marked done");
        }
        if (q.getStatus() == RequestStatus.DONE) {
            return q;
        }
        if (q.getStatus() != RequestStatus.OPEN) {
            throw BusinessRuleException.conflict("NOT_OPEN", "Request is " + q.getStatus());
        }

        q.decide(RequestStatus.DONE, staff, null, now());
        audit.record("staff:" + staff, "COMPLETE_REQUEST", q.getReservation().getId(), q.getId(), "DONE", q.getDetails());
        return q;
    }

    // ---------- Reading ----------

    @Transactional(readOnly = true)
    public List<GuestRequest> list(RequestStatus status) {
        return status == null ? requests.findAllByOrderByCreatedAtDesc()
                : requests.findByStatusOrderByCreatedAtAsc(status);
    }

    @Transactional(readOnly = true)
    public GuestRequest get(Long id) {
        return findRequest(id);
    }

    // ---------- Helpers ----------

    private Optional<GuestRequest> findDuplicate(String idempotencyKey, String action) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw BusinessRuleException.badRequest("MISSING_IDEMPOTENCY_KEY", "Header Idempotency-Key is required");
        }
        Optional<GuestRequest> existing = requests.findByIdempotencyKey(idempotencyKey);
        existing.ifPresent(q -> audit.record(AuditService.AGENT, action, q.getReservation().getId(), q.getId(),
                "DUPLICATE_IGNORED", "Same Idempotency-Key received again"));
        return existing;
    }

    private BusinessRuleException rejected(String action, Reservation r, BusinessRuleException e) {
        audit.record(AuditService.AGENT, action, r.getId(), null, "REJECTED_BY_RULE", e.getCode());
        return e;
    }

    private Reservation findReservation(String id) {
        if (id == null) {
            throw BusinessRuleException.badRequest("MISSING_RESERVATION_ID", "reservationId is required");
        }
        return reservations.findById(id.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> BusinessRuleException.notFound("RESERVATION_NOT_FOUND", "Reservation not found"));
    }

    private GuestRequest findRequest(Long id) {
        return requests.findById(id)
                .orElseThrow(() -> BusinessRuleException.notFound("REQUEST_NOT_FOUND", "Request not found"));
    }

    private static void requireStaff(String staff) {
        if (staff == null || staff.isBlank()) {
            throw BusinessRuleException.badRequest("MISSING_STAFF", "Staff name is required");
        }
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
